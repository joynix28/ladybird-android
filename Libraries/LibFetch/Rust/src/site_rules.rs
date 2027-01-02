/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! What the user lets sites do, such as to run scripts or to open connections of their own, and how their text has to look for
//! the user to read it.
//!
//! Ads and trackers are up to extensions. So this only knows a few switches, each with the sites that are an exception to it. The
//! application writes them down one per line, as the switch, `on` or `off`, and the site if the line is about one alone:
//!
//! ```text
//! scripts off
//! scripts on example.com
//! frames-of-others off
//! ```
//!
//! A line can also name the file with the addresses that lists warn of, as `dangers /a/path`. The user opens one of them anyway
//! with `dangers on example.com`.
//!
//! Android has this in the place of `content_blocker`, whose interface to C++ it keeps.

#[cfg(target_os = "android")]
mod ffi;

use libcrypto_rust::ShaHashKind;
use libcrypto_rust::sha_digest;
use liburl_rust::Url;
use liburl_rust::origin::Host;
use liburl_rust::url::HostKind;
use std::collections::HashMap;
use std::net::Ipv4Addr;
use std::net::Ipv6Addr;

#[derive(Clone, Copy, Debug, Eq, Hash, PartialEq)]
enum Switch {
    /// Pages over a connection that anyone in between can read and change.
    Unencrypted,
    /// The same, in private windows alone.
    UnencryptedInPrivate,
    /// Pages that lists warn of.
    Dangers,
    Scripts,
    ScriptsOfOthers,
    FramesOfOthers,
    FontsOfOthers,
    Calls,
    WebSockets,
    Pings,
    /// What makes pages easier to read. These are off unless the user wants them.
    UnderlinedLinks,
    SpacedText,
    SystemFont,
    Stillness,
}

impl Switch {
    fn from_name(name: &str) -> Option<Self> {
        Some(match name {
            "unencrypted" => Self::Unencrypted,
            "unencrypted-in-private" => Self::UnencryptedInPrivate,
            "dangers" => Self::Dangers,
            "scripts" => Self::Scripts,
            "scripts-of-others" => Self::ScriptsOfOthers,
            "frames-of-others" => Self::FramesOfOthers,
            "fonts-of-others" => Self::FontsOfOthers,
            "calls" => Self::Calls,
            "websockets" => Self::WebSockets,
            "pings" => Self::Pings,
            "underlined-links" => Self::UnderlinedLinks,
            "spaced-text" => Self::SpacedText,
            "system-font" => Self::SystemFont,
            "stillness" => Self::Stillness,
            _ => return None,
        })
    }
}

/// The addresses that lists warn of: the first 8 bytes of the SHA-256 of each, in order.
///
/// An address is a host, for everything that is there, or a host with a path and a query, for a file on a site that is fine.
/// The application gets the lists, so that no address that the user goes to ever leaves the device.
#[derive(Debug, Default, PartialEq)]
struct Dangers(Vec<u64>);

impl Dangers {
    /// Without the file there are none. The sandbox keeps it from the processes that show pages, which do not need it: the Hub
    /// loads the documents.
    fn from_file(path: &str) -> Self {
        let bytes = std::fs::read(path).unwrap_or_default();
        let (entries, _) = bytes.as_chunks::<8>();
        let mut entries: Vec<u64> = entries.iter().map(|entry| u64::from_be_bytes(*entry)).collect();
        if !entries.is_sorted() {
            entries.sort_unstable();
        }
        Self(entries)
    }

    fn entry(address: &str) -> Option<u64> {
        let digest = sha_digest(ShaHashKind::Sha256, address.as_bytes()).ok()?;
        digest.first_chunk::<8>().map(|start| u64::from_be_bytes(*start))
    }

    fn has(&self, address: &str) -> bool {
        Self::entry(address).is_some_and(|entry| self.0.binary_search(&entry).is_ok())
    }

    fn warn_of(&self, url: &Url) -> bool {
        let Some(host) = url.serialized_host().filter(|_| !self.0.is_empty()) else {
            return false;
        };
        let host = host.to_ascii_lowercase();
        let mut site = Some(host.as_str());
        while let Some(name) = site {
            if self.has(name) {
                return true;
            }
            // NB: What is left of an IP address without its first number is none, and lists have no whole top-level domains.
            site = (name.split_once('.').map(|(_, parent)| parent))
                .filter(|parent| parent.contains('.') && url.host_kind() == HostKind::Domain);
        }
        let path = url.serialize_path();
        let with_path = format!("{host}{path}");
        self.has(&with_path)
            || url
                .query()
                .is_some_and(|query| self.has(&format!("{with_path}?{query}")))
    }
}

/// What each of the switches for the look of pages adds to their style.
///
/// NB: The system font leaves out elements that only have a class, as icons of many sites are characters of a font.
const STYLES: [(Switch, &str); 4] = [
    (
        Switch::UnderlinedLinks,
        ":any-link { text-decoration-line: underline !important; text-underline-offset: 0.15em; }",
    ),
    (
        Switch::SpacedText,
        "p, li, dd, dt, td, th, blockquote, figcaption, h1, h2, h3, h4, h5, h6 { line-height: 1.6 !important; \
         letter-spacing: 0.06em !important; word-spacing: 0.12em !important; }",
    ),
    (
        Switch::SystemFont,
        "html, body, p, li, dd, dt, td, th, blockquote, figcaption, label, input, textarea, button, a, \
         h1, h2, h3, h4, h5, h6 { font-family: system-ui, sans-serif !important; }",
    ),
    (
        Switch::Stillness,
        "*, ::before, ::after { animation-duration: 1ms !important; animation-iteration-count: 1 !important; \
         transition-duration: 1ms !important; scroll-behavior: auto !important; }",
    ),
];

#[derive(Debug, Default, PartialEq)]
struct SiteRules {
    /// Whether something is allowed, for the sites that the user said so for, and for all others under no name.
    switches: HashMap<(Switch, Option<String>), bool>,
    dangers: Dangers,
}

impl SiteRules {
    /// Lines that are not as they have to be count for nothing, as they may be from a later version of the application.
    fn from_lines(lines: &str) -> Self {
        let mut rules = Self::default();
        for line in lines.lines() {
            let mut words = line.split_ascii_whitespace();
            let (Some(switch), Some(state)) = (words.next().and_then(Switch::from_name), words.next()) else {
                continue;
            };
            if switch == Switch::Dangers && state.starts_with('/') {
                rules.dangers = Dangers::from_file(state);
                continue;
            }
            let site = words.next().map(str::to_ascii_lowercase);
            if matches!(state, "on" | "off") && words.next().is_none() {
                rules.switches.insert((switch, site), state == "on");
            }
        }
        rules
    }

    /// The user's choice for the host or for the closest site that the host is a part of, or else that for all sites.
    fn choice(&self, switch: Switch, host: Option<&str>) -> Option<bool> {
        let mut site = host.map(str::to_ascii_lowercase);
        while let Some(name) = site {
            if let Some(choice) = self.switches.get(&(switch, Some(name.clone()))) {
                return Some(*choice);
            }
            site = name.split_once('.').map(|(_, parent)| parent.to_owned());
        }
        self.switches.get(&(switch, None)).copied()
    }

    fn allows(&self, switch: Switch, host: Option<&str>) -> bool {
        self.choice(switch, host).unwrap_or(true)
    }

    fn has_styles(&self) -> bool {
        self.switches
            .iter()
            .any(|((switch, _), is_on)| *is_on && STYLES.iter().any(|(style, _)| style == switch))
    }

    /// What goes into the style of a page for the user to read it.
    fn style(&self, url: &Url) -> String {
        let wanted = STYLES
            .iter()
            .filter(|(switch, _)| self.choice(*switch, host_of(Some(url))) == Some(true));
        wanted.map(|(_, style)| *style).collect::<Vec<_>>().join("\n")
    }

    fn blocks(&self, url: &Url, source: Option<&Url>, kind: &str) -> bool {
        match kind {
            "document" | "private-document" => {
                let host = url.serialized_host();
                let is_refused = !self.allows(Switch::Unencrypted, host)
                    || kind == "private-document" && !self.allows(Switch::UnencryptedInPrivate, host);
                url.scheme() == "http" && is_refused && !is_on_local_network(url) || self.is_danger(url)
            }
            "script" => is_of_others(url, source) && !self.allows(Switch::ScriptsOfOthers, host_of(source)),
            "subdocument" => {
                is_of_others(url, source) && !self.allows(Switch::FramesOfOthers, host_of(source))
                    || self.is_danger(url)
            }
            "font" => is_of_others(url, source) && !self.allows(Switch::FontsOfOthers, host_of(source)),
            "websocket" => !self.allows(Switch::WebSockets, host_of(source)),
            "ping" => !self.allows(Switch::Pings, host_of(source)),
            _ => false,
        }
    }

    /// Whether a list warns of the address, and the user did not open it all the same.
    fn is_danger(&self, url: &Url) -> bool {
        self.dangers.warn_of(url)
            && self
                .switches
                .get(&(Switch::Dangers, host_of(Some(url)).map(str::to_owned)))
                != Some(&true)
    }

    /// What the policy of a document has to say besides what its server says. A frame follows the page that it is in.
    fn policy(&self, url: &Url, source: Option<&Url>, kind: &str) -> String {
        let page = if kind == "subdocument" { source } else { Some(url) };
        let mut directives = Vec::new();
        if !self.allows(Switch::Scripts, host_of(page)) {
            directives.push("script-src 'none'");
        }
        if !self.allows(Switch::Calls, host_of(page)) {
            directives.push("webrtc 'block'");
        }
        directives.join("; ")
    }
}

fn host_of(url: Option<&Url>) -> Option<&str> {
    url.and_then(Url::serialized_host)
}

fn site_of(url: &Url) -> Option<String> {
    let host = Host {
        kind: url.host_kind(),
        serialization: url.serialized_host()?.to_owned(),
    };
    Some(host.registrable_domain().unwrap_or(host.serialization))
}

/// Whether a page gets something from another site than its own.
fn is_of_others(url: &Url, source: Option<&Url>) -> bool {
    source.and_then(site_of) != site_of(url)
}

/// Whether the host is a device in the network of the user, which hardly ever has a certificate.
fn is_on_local_network(url: &Url) -> bool {
    let Some(host) = url.serialized_host() else {
        return false;
    };
    match url.host_kind() {
        HostKind::Ipv4 => (host.parse::<Ipv4Addr>())
            .is_ok_and(|address| address.is_loopback() || address.is_private() || address.is_link_local()),
        HostKind::Ipv6 => (host.trim_matches(['[', ']']).parse::<Ipv6Addr>())
            .is_ok_and(|address| address.is_loopback() || address.is_unique_local() || address.is_unicast_link_local()),
        HostKind::Domain => {
            !host.contains('.')
                || [".localhost", ".local", ".home.arpa", ".lan", ".internal"]
                    .iter()
                    .any(|end| host.ends_with(end))
        }
        HostKind::Null | HostKind::Opaque => false,
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use liburl_rust::BasicParseOptions;
    use liburl_rust::basic_parse;

    fn url(text: &str) -> Url {
        basic_parse(text, BasicParseOptions::new()).unwrap()
    }

    #[test]
    fn nothing_is_off_without_rules() {
        let rules = SiteRules::default();
        assert!(!rules.blocks(&url("http://example.com/"), None, "document"));
        assert_eq!(rules.policy(&url("https://example.com/"), None, "document"), "");
    }

    #[test]
    fn a_site_is_an_exception() {
        let rules = SiteRules::from_lines("scripts off\nscripts on example.com\ncalls off");
        let (off, on) = ("script-src 'none'; webrtc 'block'", "webrtc 'block'");
        assert_eq!(rules.policy(&url("https://example.org/"), None, "document"), off);
        assert_eq!(rules.policy(&url("https://example.com/"), None, "document"), on);
        assert_eq!(rules.policy(&url("https://news.example.com/"), None, "document"), on);
        assert_eq!(rules.policy(&url("https://notexample.com/"), None, "document"), off);
        // What is in the page follows the page.
        let page = url("https://example.com/");
        assert_eq!(
            rules.policy(&url("https://ads.example.org/"), Some(&page), "subdocument"),
            on
        );
    }

    #[test]
    fn the_closest_site_decides() {
        let rules = SiteRules::from_lines("scripts off example.com\nscripts on shop.example.com");
        assert!(rules.allows(Switch::Scripts, Some("shop.example.com")));
        assert!(rules.allows(Switch::Scripts, Some("a.shop.example.com")));
        assert!(!rules.allows(Switch::Scripts, Some("blog.example.com")));
        assert!(rules.allows(Switch::Scripts, Some("example.org")));
    }

    #[test]
    fn devices_at_home_need_no_encryption() {
        let rules = SiteRules::from_lines("unencrypted off\nunencrypted on old.example.com");
        for address in [
            "http://example.com/",
            "http://8.8.8.8/",
            "http://[2001:db8::1]/",
            "http://172.32.0.1/",
        ] {
            assert!(rules.blocks(&url(address), None, "document"), "{address}");
        }
        for address in [
            "https://example.com/",
            "http://old.example.com/",
            "http://localhost:8000/",
            "http://router/",
            "http://printer.local/",
            "http://192.168.1.1/",
            "http://10.0.0.7/",
            "http://172.16.0.1/",
            "http://[::1]/",
            "http://[fe80::1]/",
            "http://[fd00::1]/",
        ] {
            assert!(!rules.blocks(&url(address), None, "document"), "{address}");
        }
    }

    #[test]
    fn private_windows_can_be_stricter() {
        let rules = SiteRules::from_lines("unencrypted-in-private off\nunencrypted-in-private on old.example.com");
        assert!(rules.blocks(&url("http://example.com/"), None, "private-document"));
        assert!(!rules.blocks(&url("http://example.com/"), None, "document"));
        assert!(!rules.blocks(&url("http://old.example.com/"), None, "private-document"));
        assert!(!rules.blocks(&url("http://192.168.1.1/"), None, "private-document"));
        assert!(!rules.blocks(&url("https://example.com/"), None, "private-document"));
        // What is refused everywhere is refused here too.
        let rules = SiteRules::from_lines("unencrypted off");
        assert!(rules.blocks(&url("http://example.com/"), None, "private-document"));
    }

    fn with_dangers(addresses: &[&str], lines: &str) -> SiteRules {
        let mut rules = SiteRules::from_lines(lines);
        let mut entries: Vec<u64> = addresses.iter().filter_map(|address| Dangers::entry(address)).collect();
        entries.sort_unstable();
        rules.dangers = Dangers(entries);
        rules
    }

    #[test]
    fn addresses_on_a_list_are_refused() {
        let rules = with_dangers(
            &[
                "bad.example",
                "files.example/a/b.apk",
                "files.example/get?id=7",
                "203.0.113.7",
            ],
            "",
        );
        for address in [
            "https://bad.example/",
            "https://login.BAD.example/sign-in",
            "https://files.example/a/b.apk",
            "https://files.example/a/b.apk?from=mail",
            "https://files.example/get?id=7",
            "http://203.0.113.7/x",
        ] {
            assert!(rules.blocks(&url(address), None, "document"), "{address}");
            assert!(rules.blocks(&url(address), None, "private-document"), "{address}");
            assert!(rules.blocks(&url(address), None, "subdocument"), "{address}");
        }
        for address in [
            "https://notbad.example/",
            "https://bad.example.org/",
            "https://files.example/",
            "https://files.example/get?id=8",
            "http://1.203.0.113/",
        ] {
            assert!(!rules.blocks(&url(address), None, "document"), "{address}");
        }
    }

    #[test]
    fn the_user_can_open_what_a_list_warns_of() {
        let rules = with_dangers(&["bad.example"], "dangers on www.bad.example");
        assert!(!rules.blocks(&url("https://www.bad.example/"), None, "document"));
        // NB: That goes for the address that the user saw alone.
        assert!(rules.blocks(&url("https://login.bad.example/"), None, "document"));
    }

    #[test]
    fn the_list_is_a_file() {
        let path = std::env::temp_dir().join(format!("dangers-{}", std::process::id()));
        let entries: Vec<u8> = (["b.example", "a.example", "c.example"].iter())
            .flat_map(|address| Dangers::entry(address).unwrap().to_be_bytes())
            .collect();
        std::fs::write(&path, entries).unwrap();
        let rules = SiteRules::from_lines(&format!("dangers {}", path.display()));
        std::fs::remove_file(&path).unwrap();
        assert!(
            ["https://a.example/", "https://b.example/", "https://c.example/"]
                .iter()
                .all(|address| rules.blocks(&url(address), None, "document"))
        );
        assert!(!rules.blocks(&url("https://d.example/"), None, "document"));
        assert_eq!(SiteRules::from_lines("dangers /nowhere/at/all"), SiteRules::default());
    }

    #[test]
    fn the_look_of_pages_is_up_to_the_user() {
        assert!(!SiteRules::default().has_styles());
        assert!(!SiteRules::from_lines("scripts on").has_styles());
        let rules =
            SiteRules::from_lines("underlined-links on\nunderlined-links off example.com\nspaced-text on example.org");
        assert!(rules.has_styles());
        assert!(rules.style(&url("https://news.example/")).starts_with(":any-link"));
        assert_eq!(rules.style(&url("https://www.example.com/")), "");
        assert_eq!(rules.style(&url("https://example.org/")).lines().count(), 2);
    }

    #[test]
    fn other_lines_count_for_nothing() {
        let lines = "scripts\nscripts maybe\nsmells off\nscripts off a.com b.com\n\n||ads.example.com^\n";
        assert_eq!(SiteRules::from_lines(lines), SiteRules::default());
    }
}
