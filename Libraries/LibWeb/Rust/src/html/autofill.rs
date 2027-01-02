/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! What the browser fills in for the user, such as who the user is on a site: what the fields of a page take, what the
//! user submits with them, and filling them in.
//!
//! The browser process keeps the values, and sends them here only once the user chose them for the page.

use ak::Utf16String;

use super::autocomplete::autocomplete;
use super::focus::{focused_area, is_focusable};
use super::form::submittable_elements;
use super::form_owner::form_owner;
use super::input_interaction::{commit_pending_changes, set_has_uncommitted_changes};
use super::input_state::{self, facts, is_mutable, type_state};
use super::key_input::{InputType, TargetRange};
use super::presentational_hints::attribute;
use super::text_control::{
    SELECTION_DIRECTION_NONE, SelectionSource, TEXT_CONTROL_VALUE_WAS_LAST_CHANGED_BY_USER_EDIT,
    reveal_cursor_after_edit, set_the_selection_range, set_user_validity, text_control_core,
};
use super::text_control_editing::will_fire_user_edit_input_event;
use crate::dom::dispatch::{PlatformInputEvent, create_beforeinput_event, fire_input_event, fire_user_input_event};
use crate::dom::element::as_element;
use crate::dom::element_core::{
    INPUT_TYPE_STATE_EMAIL, INPUT_TYPE_STATE_NUMBER, INPUT_TYPE_STATE_PASSWORD, INPUT_TYPE_STATE_TELEPHONE,
    INPUT_TYPE_STATE_TEXT,
};
use crate::dom::entry_node::EntryNode;
use crate::dom::hooks::{self, SubmittedField};
use crate::dom::node_class::NodeClassId;
use crate::dom::node_ref::NodeRef;
use crate::dom::rooted_nodes::with_rooted_node_list;
use crate::editing::history::forget_steps_for;
use crate::stage::{MainThread, MayRunScript};
use libwebcommon_rust::infra::strings::split_on_ascii_whitespace;

/// The autofill field names of who the user is on a site.
/// https://html.spec.whatwg.org/multipage/form-control-infrastructure.html#autofill-field
const USERNAME: &str = "username";
const CURRENT_PASSWORD: &str = "current-password";
const NEW_PASSWORD: &str = "new-password";
const EMAIL: &str = "email";
const TELEPHONE: &str = "tel";

/// Whether `node` is an input element that takes text of one line.
fn takes_text(node: NodeRef) -> bool {
    node.class_id() == NodeClassId::HTMLInputElement
        && matches!(
            type_state(node),
            INPUT_TYPE_STATE_TEXT
                | INPUT_TYPE_STATE_EMAIL
                | INPUT_TYPE_STATE_TELEPHONE
                | INPUT_TYPE_STATE_NUMBER
                | INPUT_TYPE_STATE_PASSWORD
        )
}

fn is_password(field: NodeRef) -> bool {
    type_state(field) == INPUT_TYPE_STATE_PASSWORD
}

/// The fields that the user fills in together with `control`, in tree order: those of its form, or those of its tree
/// that have no form.
fn fields_around(control: NodeRef) -> Vec<NodeRef> {
    match form_owner(control) {
        Some(form) => submittable_elements(form).filter(|&field| takes_text(field)).collect(),
        None => control
            .root()
            .inclusive_descendants()
            .filter(|&node| takes_text(node) && form_owner(node).is_none())
            .collect(),
    }
}

/// The autofill field name that the autocomplete attribute of `field` gives it, if any.
fn name_given_by_page(main_thread: &MainThread<'_>, field: NodeRef) -> Option<String> {
    let value = autocomplete(main_thread, field);
    let units = value.to_utf16();
    // NB: The field name is the last token, but for a token of the credential type after it.
    String::from_utf16_lossy(&units)
        .split_ascii_whitespace()
        .rfind(|token| !token.eq_ignore_ascii_case("webauthn"))
        .map(str::to_ascii_lowercase)
        .filter(|name| name != "on" && name != "off")
}

/// The autofill field name of `field`, which is one of `fields`, if it has one.
///
/// NB: Most sites do not say which of their fields is which, and many ask the browser to keep out of them. What is left
///     is how forms are made: the field before the first password says whose it is, a form to make an account has the
///     password twice, and a form to change a password has the one from before first.
fn name_of_field(main_thread: &MainThread<'_>, field: NodeRef, fields: &[NodeRef]) -> Option<String> {
    let given = name_given_by_page(main_thread, field);
    let passwords: Vec<NodeRef> = fields.iter().copied().filter(|&field| is_password(field)).collect();
    if is_password(field) {
        if given.as_deref() == Some(CURRENT_PASSWORD) || given.as_deref() == Some(NEW_PASSWORD) {
            return given;
        }
        let index = passwords.iter().position(|&password| password == field);
        let is_new = match passwords.len() {
            0 | 1 => false,
            2 => !passwords
                .iter()
                .any(|&password| name_given_by_page(main_thread, password).as_deref() == Some(CURRENT_PASSWORD)),
            _ => index != Some(0),
        };
        return Some(if is_new { NEW_PASSWORD } else { CURRENT_PASSWORD }.into());
    }
    let has_username = fields
        .iter()
        .any(|&field| name_given_by_page(main_thread, field).as_deref() == Some(USERNAME));
    if let Some(&first_password) = passwords.first()
        && !has_username
    {
        let before = fields.iter().copied().take_while(|&field| field != first_password);
        if before.last() == Some(field) {
            return Some(USERNAME.into());
        }
    }
    given.or_else(|| match type_state(field) {
        INPUT_TYPE_STATE_EMAIL => Some(EMAIL.into()),
        INPUT_TYPE_STATE_TELEPHONE => Some(TELEPHONE.into()),
        _ => None,
    })
}

/// Tells the browser process that the user went into `control`, if it takes something that the browser may have.
///
/// Runs no script.
pub(crate) fn did_enter_field(main_thread: &mut MainThread<'_>, control: NodeRef) {
    if !takes_text(control) {
        return;
    }
    if let Some(name) = name_of_field(main_thread, control, &fields_around(control)) {
        hooks::did_enter_autofill_field(
            main_thread,
            control.document(),
            &Utf16String::from_ascii(name.as_bytes()),
        );
    }
}

/// Tells the browser process who the user is on the site, as `form` is about to be submitted, for the browser to offer
/// to keep it.
///
/// Runs no script.
pub(crate) fn will_submit(main_thread: &mut MainThread<'_>, form: NodeRef) {
    let fields: Vec<NodeRef> = submittable_elements(form).filter(|&field| takes_text(field)).collect();
    let mut submitted: Vec<(Utf16String, Utf16String)> = Vec::new();
    for &field in &fields {
        let Some(name) = name_of_field(main_thread, field, &fields) else {
            continue;
        };
        if ![USERNAME, CURRENT_PASSWORD, NEW_PASSWORD, EMAIL, TELEPHONE].contains(&name.as_str()) {
            continue;
        }
        let value = input_state::value(main_thread, field);
        if !value.is_empty() {
            submitted.push((Utf16String::from_ascii(name.as_bytes()), value));
        }
    }
    // NB: Sites that ask for the password on a page of its own ask who the user is on the one before. Other forms with an
    //     address in them, such as those for a newsletter, are of no interest.
    let has_password = fields.iter().any(|&field| is_password(field));
    let is_first_step = fields.len() == 1
        && name_given_by_page(main_thread, fields[0]).is_some_and(|name| name == USERNAME || name == EMAIL);
    if submitted.is_empty() || !(has_password || is_first_step) {
        return;
    }
    let submitted: Vec<SubmittedField> = submitted
        .iter()
        .map(|(name, value)| SubmittedField {
            name: name.raw_identity(),
            value: value.raw_identity(),
        })
        .collect();
    hooks::will_submit_autofill_fields(main_thread, form.document(), &submitted);
}

/// Replaces the value of `input` with `value`, which the user chose, as if the user had typed it.
fn fill_in(main_thread: &mut MayRunScript<'_>, input: NodeRef, value: &Utf16String) {
    let previous_value = input_state::value(main_thread, input);
    let previous_type = type_state(input);
    let beforeinput_event = PlatformInputEvent {
        input_type: InputType::InsertReplacementText,
        data: value.raw_identity(),
        has_data: true,
        is_composition: false,
        target_range: TargetRange::none(),
    };
    // NB: The event stays on the stack while listeners run, which keeps it alive.
    let event = create_beforeinput_event(main_thread, input, &beforeinput_event);
    if !fire_user_input_event(main_thread, event, input).not_canceled {
        return;
    }
    if type_state(input) != previous_type || !is_mutable(main_thread, input, facts(previous_type)) {
        return;
    }

    input_state::set_value(main_thread, input, value.clone())
        .ok()
        .expect("the value of a text field can be set");
    let value_changed = input_state::value(main_thread, input) != previous_value;
    if value_changed {
        forget_steps_for(main_thread, input);
    }
    let end = Some(u32::try_from(value.length_in_code_units()).unwrap_or(u32::MAX));
    set_the_selection_range(
        main_thread,
        input,
        end,
        end,
        SELECTION_DIRECTION_NONE,
        SelectionSource::Ui,
    );
    text_control_core(&input).set(TEXT_CONTROL_VALUE_WAS_LAST_CHANGED_BY_USER_EDIT, true);
    set_has_uncommitted_changes(input, true);
    set_user_validity(main_thread, input, true);
    will_fire_user_edit_input_event(main_thread, input, value_changed);
    fire_input_event(
        main_thread,
        input,
        ak::fly_string_raw!("insertReplacementText"),
        Some(value),
    );
    reveal_cursor_after_edit(main_thread, input);
    commit_pending_changes(main_thread, input);
}

/// Fills in the fields around the one that has the focus in `document`, each with the value of `entries` that has its
/// autofill field name, if any. Answers whether there was such a field.
///
/// NB: A field that the user cannot see stays as it is, as a page could otherwise have more from the user than what the
///     user agreed to.
///
/// # Safety
///
/// `entries` must point to `count` entries, each with the raw words of live strings that the caller keeps.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn rust_html_fill_in_fields(
    document: EntryNode<'_>,
    entries: *const SubmittedField,
    count: usize,
) -> bool {
    // SAFETY: Guaranteed by the caller.
    let entries: Vec<(String, Utf16String)> = unsafe { core::slice::from_raw_parts(entries, count) }
        .iter()
        .map(|entry| {
            // SAFETY: Guaranteed by the caller.
            let (name, value) = unsafe {
                (
                    Utf16String::from_raw_borrowed(entry.name),
                    Utf16String::from_raw_borrowed(entry.value),
                )
            };
            (String::from_utf16_lossy(&name.to_utf16()), value.clone())
        })
        .collect();
    let (mut main_thread, document) = document.enter_to_run_script();
    let main_thread = &mut main_thread;
    let Some(control) = focused_area(document).filter(|&area| takes_text(area)) else {
        return false;
    };
    let fields = fields_around(control);
    let names: Vec<Option<String>> = fields
        .iter()
        .map(|&field| name_of_field(main_thread, field, &fields))
        .collect();
    let mut did_fill = false;
    // SAFETY: The call is made on the main thread.
    unsafe {
        with_rooted_node_list(|rooted_fields| {
            fields.iter().for_each(|&field| rooted_fields.push(field));
            for (index, name) in names.iter().enumerate() {
                let field = rooted_fields.get(index);
                let value = entries
                    .iter()
                    .find(|(entry_name, _)| Some(entry_name) == name.as_ref())
                    .map(|(_, value)| value);
                let Some(value) = value else {
                    continue;
                };
                // NB: Scripts that hear of a field can have changed the ones after it.
                if takes_text(field)
                    && is_mutable(main_thread, field, facts(type_state(field)))
                    && is_focusable(main_thread, field)
                {
                    fill_in(main_thread, field, value);
                    did_fill = true;
                }
            }
        });
    }
    did_fill
}

/// The value of the href attribute of the first link to a web application manifest in `document`, as a raw word whose
/// reference passes to the caller. Empty where there is none.
/// https://w3c.github.io/manifest/#using-a-link-element-to-link-to-a-manifest
///
/// Runs no script.
#[unsafe(no_mangle)]
pub extern "C" fn rust_html_address_of_manifest(document: EntryNode<'_>) -> usize {
    let (main_thread, document) = document.enter();
    let address = document
        .descendants()
        .filter(|node| node.class_id() == NodeClassId::HTMLLinkElement)
        .find_map(|link| {
            let link = as_element(&main_thread, link);
            let relationship = attribute(link, ak::fly_string_raw!("rel"))?;
            split_on_ascii_whitespace(relationship.units())
                .any(|token| token.eq_ignore_ascii_case("manifest"))
                .then(|| attribute(link, ak::fly_string_raw!("href")))
                .flatten()
                .map(|address| address.to_utf16_string())
        });
    address.unwrap_or_default().into_raw()
}
