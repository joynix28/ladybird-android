/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

#include <AK/Base64.h>
#include <AK/HashMap.h>
#include <AK/JsonObject.h>
#include <AK/LexicalPath.h>
#include <AK/Memory.h>
#include <AK/RefCounted.h>
#include <AK/ScopeGuard.h>
#include <LibCore/DirIterator.h>
#include <LibCore/Environment.h>
#include <LibCore/EventLoop.h>
#include <LibCore/File.h>
#include <LibCore/System.h>
#include <LibFileSystem/FileSystem.h>
#include <LibWebView/PasskeyTransferAndroid.h>
#include <LibWebView/PlatformAuthenticatorBackend.h>
#include <RustFFI.h>
#include <errno.h>
#include <unistd.h>

namespace WebView {

// The passkeys of the browser are files in a directory of its own, which the system keeps from other applications. The
// private key of each is encrypted with the key of a vault (Libraries/LibWebView/Rust/src/passkey_vault.rs), whose record
// is one more file.
//
// What opens the vault is a secret that the application makes, and that nobody ever sees. The application keeps it
// encrypted with a key of the Android Keystore, which the hardware of the device only uses once the system verified the
// user, with a fingerprint, a face or the code of the device. The backend asks the application for the secret where it
// asks the user for a PIN on systems that cannot verify them.
static constexpr auto passkey_extension = ".passkey"sv;

class PlatformAuthenticatorBackendAndroid final : public PlatformAuthenticatorBackend {
public:
    explicit PlatformAuthenticatorBackendAndroid(ByteString directory)
        : m_directory(move(directory))
    {
    }

    virtual ~PlatformAuthenticatorBackendAndroid() override
    {
        secure_zero(m_vault_key.data(), m_vault_key.size());
    }

    // NB: The application keeps this file there for as long as the device has a screen lock.
    virtual bool can_verify_user() override { return FileSystem::exists(path_of("device-is-secure"sv)); }
    virtual bool verifies_user_with_pin() const override { return true; }
    virtual bool can_keep_credentials() override { return can_verify_user(); }
    virtual bool can_have_credentials() override { return !paths_of_credentials().is_empty(); }

    virtual u64 verify_user(String const&, RequestPin request_pin, Function<void(bool)> on_complete) override
    {
        auto verification = make_ref_counted<UserVerification>();
        verification->id = ++m_user_verification_id;
        verification->on_complete = move(on_complete);
        m_user_verifications.set(verification->id, verification);

        // NB: The answer comes later, also when the application gives it at once.
        Core::EventLoop::current().deferred_invoke([this, verification, request_pin = move(request_pin)] {
            if (!m_user_verifications.contains(verification->id))
                return;
            if (!request_pin) {
                finish_user_verification(verification->id, {});
                return;
            }
            auto record = read(path_of("vault"sv));
            auto reason = record.has_value() ? PinPromptReason::BrowserPinRequired : PinPromptReason::NewBrowserPin;
            request_pin(reason, [this, verification, record = move(record)](Optional<String> secret) {
                if (m_user_verifications.contains(verification->id))
                    did_get_secret(*verification, record, secret);
            });
        });
        return verification->id;
    }

    virtual void cancel_user_verification(u64 user_verification_id) override
    {
        // NB: The user verification is over at once, so that a secret that comes after this opens nothing.
        auto verification = m_user_verifications.take(user_verification_id);
        if (!verification.has_value())
            return;
        Core::EventLoop::current().deferred_invoke([verification = verification.release_value()] {
            verification->on_complete(false);
        });
    }

    virtual Optional<Vector<PublicKeyCredentialSource>> load_credentials() override
    {
        Vector<PublicKeyCredentialSource> credentials;
        for (auto const& path : paths_of_credentials()) {
            auto id = decode_base64url(LexicalPath::title(path));
            auto data = read(path);
            if (id.is_error() || !data.has_value())
                return {};
            if (auto credential = deserialize_credential(id.release_value(), *data); credential.has_value())
                credentials.append(credential.release_value());
            else
                warnln("Passkeys: {} is not a passkey", LexicalPath::basename(path));
        }
        return credentials;
    }

    virtual bool store_credential(PublicKeyCredentialSource const& credential) override
    {
        // NB: A private key that is not encrypted must not get to the disk.
        if (FFI::webview_authenticator_is_credential_private_key({ credential.private_key.data(), credential.private_key.size() }))
            return false;
        auto data = serialize_credential(credential);
        return write(path_of_credential(credential.id), data);
    }

    virtual void update_credential(PublicKeyCredentialSource const& credential) override
    {
        if (has_credential(credential.id).value_or(false) && !store_credential(credential))
            warnln("Passkeys: Could not write what changed in a passkey for {}", credential.rp_id);
    }

    virtual bool remove_credential(ReadonlyBytes credential_id) override
    {
        auto path = path_of_credential(credential_id);
        return !FileSystem::exists(path) || !Core::System::unlink(path).is_error();
    }

    virtual Optional<bool> has_credential(ReadonlyBytes credential_id) override
    {
        return FileSystem::exists(path_of_credential(credential_id));
    }

    virtual bool unprotect_private_key(PublicKeyCredentialSource& credential) override
    {
        if (m_vault_key.is_empty())
            return false;
        ByteBuffer private_key;
        if (!FFI::webview_passkey_vault_unseal(ffi_bytes(m_vault_key), ffi_bytes(credential.id), ffi_bytes(credential.private_key), &private_key, take_bytes))
            return false;
        credential.private_key = move(private_key);
        return true;
    }

    virtual void protect_private_key(PublicKeyCredentialSource& credential) override
    {
        if (m_vault_key.is_empty() || !FFI::webview_authenticator_is_credential_private_key({ credential.private_key.data(), credential.private_key.size() }))
            return;
        ByteBuffer sealed_private_key;
        if (!FFI::webview_passkey_vault_seal(ffi_bytes(m_vault_key), ffi_bytes(credential.id), ffi_bytes(credential.private_key), &sealed_private_key, take_bytes))
            return;
        secure_zero(credential.private_key.data(), credential.private_key.size());
        credential.private_key = move(sealed_private_key);
    }

private:
    struct UserVerification : public RefCounted<UserVerification> {
        u64 id { 0 };
        Function<void(bool)> on_complete;
    };

    static FFI::FfiBytes ffi_bytes(ReadonlyBytes bytes) { return { bytes.data(), bytes.size() }; }

    // NB: The bytes can be a key. They go to the buffer that keeps them, so that no other buffer has a copy left.
    static void take_bytes(void* context, FFI::FfiBytes bytes)
    {
        auto& buffer = *static_cast<ByteBuffer*>(context);
        buffer.resize(bytes.length);
        ReadonlyBytes { bytes.data, bytes.length }.copy_to(buffer.bytes());
    }

    ByteString path_of(StringView name) const { return LexicalPath::join(m_directory, name).string(); }
    ByteString path_of_credential(ReadonlyBytes credential_id) const
    {
        return path_of(ByteString::formatted("{}{}", MUST(encode_base64url(credential_id, AK::OmitPadding::Yes)), passkey_extension));
    }

    Vector<ByteString> paths_of_credentials() const
    {
        Vector<ByteString> paths;
        Core::DirIterator iterator(m_directory, Core::DirIterator::SkipDots);
        while (iterator.has_next()) {
            if (auto path = iterator.next_full_path(); path.ends_with(passkey_extension))
                paths.append(move(path));
        }
        return paths;
    }

    static Optional<ByteBuffer> read(ByteString const& path)
    {
        auto file = Core::File::open(path, Core::File::OpenMode::Read);
        if (file.is_error())
            return {};
        auto data = file.value()->read_until_eof();
        if (data.is_error())
            return {};
        return data.release_value();
    }

    // NB: The file gets its name once all of it is on the disk, so that a device that turns off costs no passkey.
    static bool write(ByteString const& path, ReadonlyBytes data)
    {
        auto new_path = ByteString::formatted("{}.new", path);
        auto result = [&] -> ErrorOr<void> {
            auto file = TRY(Core::File::open(new_path, Core::File::OpenMode::Write | Core::File::OpenMode::Truncate, 0600));
            TRY(file->write_until_depleted(data));
            if (fsync(file->fd()) < 0)
                return Error::from_errno(errno);
            return Core::System::rename(new_path, path);
        }();
        if (result.is_error()) {
            warnln("Passkeys: Could not write {}: {}", LexicalPath::basename(path), result.error());
            (void)Core::System::unlink(new_path);
        }
        return !result.is_error();
    }

    void did_get_secret(UserVerification& verification, Optional<ByteBuffer> const& record, Optional<String> const& secret)
    {
        // NB: The user answers in their own time, and another request can have made the vault by then.
        if (!secret.has_value() || secret->bytes().size() < shortest_browser_pin || read(path_of("vault"sv)) != record) {
            finish_user_verification(verification.id, {});
            return;
        }
        ByteBuffer vault_key;
        ScopeGuard clear_vault_key = [&] { secure_zero(vault_key.data(), vault_key.size()); };
        if (record.has_value()) {
            if (FFI::webview_passkey_vault_open(ffi_bytes(*record), ffi_bytes(secret->bytes()), &vault_key, take_bytes) != FFI::FfiVaultOpenResult::Opened)
                warnln("Passkeys: The application gave a secret that does not open the vault");
            finish_user_verification(verification.id, vault_key);
            return;
        }
        struct NewVault {
            ByteBuffer record;
            ByteBuffer& key;
        } new_vault { {}, vault_key };
        bool did_create = FFI::webview_passkey_vault_create(
            ffi_bytes(secret->bytes()), &new_vault,
            [](void* context, FFI::FfiBytes bytes) { take_bytes(&static_cast<NewVault*>(context)->record, bytes); },
            [](void* context, FFI::FfiBytes bytes) { take_bytes(&static_cast<NewVault*>(context)->key, bytes); });
        if (!did_create || !write(path_of("vault"sv), new_vault.record)) {
            finish_user_verification(verification.id, {});
            return;
        }
        finish_user_verification(verification.id, vault_key);
    }

    // Ends the user verification. The user is verified when there is the key of the vault, and the private keys can then
    // be used until the caller has its answer.
    void finish_user_verification(u64 user_verification_id, ReadonlyBytes vault_key)
    {
        auto verification = m_user_verifications.take(user_verification_id);
        if (!verification.has_value())
            return;
        m_vault_key.resize(vault_key.size());
        vault_key.copy_to(m_vault_key.bytes());
        (*verification)->on_complete(!vault_key.is_empty());
        secure_zero(m_vault_key.data(), m_vault_key.size());
        m_vault_key.clear();
    }

    ByteString m_directory;
    ByteBuffer m_vault_key;
    HashMap<u64, NonnullRefPtr<UserVerification>> m_user_verifications;
    u64 m_user_verification_id { 0 };
};

OwnPtr<PlatformAuthenticatorBackend> PlatformAuthenticatorBackend::create()
{
    auto directory = Core::Environment::get("LADYBIRD_PASSKEYS_DIRECTORY"sv);
    if (!directory.has_value())
        return {};
    return make<PlatformAuthenticatorBackendAndroid>(ByteString { *directory });
}

// Gives the backend once its vault is open, or nothing if it does not open. The private keys can be used until the action returns.
static void open_vault(String secret, Function<void(PlatformAuthenticatorBackend*)> action)
{
    auto backend = PlatformAuthenticatorBackend::create();
    if (!backend) {
        action(nullptr);
        return;
    }
    auto& vault = *backend;
    auto give_secret = [secret = move(secret)](PinPromptReason, Function<void(Optional<String>)> on_pin) { on_pin(secret); };
    vault.verify_user({}, move(give_secret), [backend = move(backend), action = move(action)](bool is_open) mutable {
        action(is_open ? backend.ptr() : nullptr);
        // NB: The backend calls this, and has things to do after that.
        Core::EventLoop::current().deferred_invoke([backend = move(backend)] { });
    });
}

void export_passkeys(String secret, Function<void(Optional<JsonArray>)> on_complete)
{
    open_vault(move(secret), [on_complete = move(on_complete)](PlatformAuthenticatorBackend* backend) {
        auto credentials = backend ? backend->load_credentials() : OptionalNone {};
        if (!credentials.has_value()) {
            on_complete({});
            return;
        }
        auto encode = [](ReadonlyBytes bytes) { return MUST(encode_base64url(bytes, AK::OmitPadding::Yes)); };
        JsonArray passkeys;
        for (auto& credential : *credentials) {
            if (!backend->unprotect_private_key(credential))
                continue;
            JsonObject passkey;
            passkey.set("type"sv, "passkey"sv);
            passkey.set("credentialId"sv, encode(credential.id));
            passkey.set("rpId"sv, credential.rp_id);
            passkey.set("username"sv, credential.user_name.map([](auto const& name) { return name.to_utf8(); }).value_or({}));
            passkey.set("userDisplayName"sv, credential.user_display_name.map([](auto const& name) { return name.to_utf8(); }).value_or({}));
            passkey.set("userHandle"sv, credential.user_handle.has_value() ? encode(*credential.user_handle) : String {});
            passkey.set("key"sv, encode(credential.private_key));
            passkeys.must_append(move(passkey));
            secure_zero(credential.private_key.data(), credential.private_key.size());
        }
        on_complete(move(passkeys));
    });
}

static Optional<PublicKeyCredentialSource> credential_from_exchange(JsonObject const& passkey)
{
    auto bytes = [&](StringView key) -> Optional<ByteBuffer> {
        auto encoded = passkey.get_string(key);
        if (!encoded.has_value() || encoded->is_empty())
            return {};
        auto decoded = decode_base64url(*encoded);
        return decoded.is_error() ? Optional<ByteBuffer> {} : decoded.release_value();
    };
    auto name = [&](StringView key) -> Optional<Utf16String> {
        auto text = passkey.get_string(key);
        return text.has_value() && !text->is_empty() ? Utf16String::from_utf8(*text) : Optional<Utf16String> {};
    };
    auto id = bytes("credentialId"sv);
    auto private_key = bytes("key"sv);
    auto rp_id = passkey.get_string("rpId"sv);
    if (!id.has_value() || !private_key.has_value() || !rp_id.has_value() || rp_id->is_empty())
        return {};
    // NB: Other managers of passkeys have keys of other algorithms too, which we cannot sign with.
    if (!FFI::webview_authenticator_is_credential_private_key({ private_key->data(), private_key->size() }))
        return {};
    return PublicKeyCredentialSource {
        .id = id.release_value(),
        .private_key = private_key.release_value(),
        .rp_id = *rp_id,
        .user_handle = bytes("userHandle"sv),
        .is_resident_credential = true,
        .backup_eligibility = true,
        .backup_state = true,
        .user_name = name("username"sv),
        .user_display_name = name("userDisplayName"sv),
        .creation_time = UnixDateTime::now(),
    };
}

void import_passkeys(String secret, JsonArray passkeys, Function<void(Optional<size_t>)> on_complete)
{
    open_vault(move(secret), [passkeys = move(passkeys), on_complete = move(on_complete)](PlatformAuthenticatorBackend* backend) {
        if (!backend) {
            on_complete({});
            return;
        }
        size_t count = 0;
        for (auto const& passkey : passkeys.values()) {
            if (!passkey.is_object())
                continue;
            auto credential = credential_from_exchange(passkey.as_object());
            if (!credential.has_value())
                continue;
            if (!backend->has_credential(credential->id).value_or(false)) {
                backend->protect_private_key(*credential);
                if (!backend->store_credential(*credential))
                    continue;
            }
            ++count;
        }
        on_complete(count);
    });
}

}
