/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! What the fingers on a page do without the page, which its `touch-action` can keep for the page.

use ak::Utf16String;
use libcompositing_rust::css_pixels::FfiCssPixelPoint;
use libjs_rust::api::Vm;
use libweb_rust::computed_style_read::computed_style_map::serialized_computed_value;
use libweb_rust::html::pointer_input;
use libweb_rust::property_id;

use super::legacy_mouse::shadow_including_inclusive_ancestors;
use crate::bindings::dom_node::DomNode;
use crate::bindings::world::on_main_thread;

/// https://w3c.github.io/pointerevents/#dfn-touch-behavior
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub(super) struct TouchBehaviors {
    pans_horizontally: bool,
    pans_vertically: bool,
    zooms: bool,
}

impl TouchBehaviors {
    pub(super) const ALL: Self = Self {
        pans_horizontally: true,
        pans_vertically: true,
        zooms: true,
    };

    /// The behaviors of a finger that goes down on `target`, which every element around it has to allow.
    /// https://w3c.github.io/pointerevents/#determining-supported-touch-behavior
    /// FIXME: An element around the one that scrolls has no say in how the finger pans.
    pub(super) fn at(vm: &Vm, target: DomNode) -> Self {
        let cx = on_main_thread(vm);
        let mut behaviors = Self::ALL;
        for ancestor in shadow_including_inclusive_ancestors(vm, Some(target))
            .values()
            .iter()
            .copied()
        {
            if !pointer_input::is_element(cx, ancestor.cell()) {
                continue;
            }
            let value =
                serialized_computed_value(cx, ancestor.cell(), property_id::TOUCH_ACTION, &Utf16String::default());
            if let Some(value) = value {
                behaviors = behaviors.and(Self::of_touch_action(&value.to_utf8()));
            }
        }
        behaviors
    }

    /// https://w3c.github.io/pointerevents/#the-touch-action-css-property
    /// NB: A pan that may only begin in one direction counts as one that may begin in both.
    fn of_touch_action(value: &str) -> Self {
        let has = |names: &[&str]| value.split(' ').any(|name| names.contains(&name));
        let allows_all = has(&["auto", "manipulation"]);
        Self {
            pans_horizontally: allows_all || has(&["pan-x", "pan-left", "pan-right"]),
            pans_vertically: allows_all || has(&["pan-y", "pan-up", "pan-down"]),
            zooms: allows_all || has(&["pinch-zoom"]),
        }
    }

    fn and(self, other: Self) -> Self {
        Self {
            pans_horizontally: self.pans_horizontally && other.pans_horizontally,
            pans_vertically: self.pans_vertically && other.pans_vertically,
            zooms: self.zooms && other.zooms,
        }
    }

    /// Whether the page keeps all that the fingers do for itself.
    pub(super) fn are_none(self) -> bool {
        !self.pans_horizontally && !self.pans_vertically && !self.zooms
    }

    /// Whether a finger that went from `start` to `position` pans.
    pub(super) fn allow_pan(self, start: FfiCssPixelPoint, position: FfiCssPixelPoint) -> bool {
        let horizontal_distance = (position.x.to_double() - start.x.to_double()).abs();
        let vertical_distance = (position.y.to_double() - start.y.to_double()).abs();
        if horizontal_distance > vertical_distance {
            self.pans_horizontally
        } else {
            self.pans_vertically
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const NONE: TouchBehaviors = TouchBehaviors {
        pans_horizontally: false,
        pans_vertically: false,
        zooms: false,
    };

    #[test]
    fn touch_action_is_read() {
        assert_eq!(TouchBehaviors::of_touch_action("auto"), TouchBehaviors::ALL);
        assert_eq!(TouchBehaviors::of_touch_action("manipulation"), TouchBehaviors::ALL);
        assert_eq!(
            TouchBehaviors::of_touch_action("pan-x pan-y pinch-zoom"),
            TouchBehaviors::ALL
        );
        assert_eq!(TouchBehaviors::of_touch_action("none"), NONE);
        assert_eq!(
            TouchBehaviors::of_touch_action("pan-up"),
            TouchBehaviors {
                pans_vertically: true,
                ..NONE
            }
        );
        assert_eq!(
            TouchBehaviors::of_touch_action("pan-left pinch-zoom"),
            TouchBehaviors {
                pans_horizontally: true,
                zooms: true,
                ..NONE
            }
        );
    }

    #[test]
    fn every_element_has_to_allow_a_behavior() {
        let pans_vertically = TouchBehaviors::of_touch_action("pan-y");
        let pans_horizontally = TouchBehaviors::of_touch_action("pan-x");
        assert_eq!(pans_vertically.and(TouchBehaviors::ALL), pans_vertically);
        assert!(pans_vertically.and(pans_horizontally).are_none());
        assert!(!pans_vertically.are_none());
    }

    #[test]
    fn a_pan_goes_by_the_direction_of_the_finger() {
        let point = |x, y| FfiCssPixelPoint {
            x: libcompositing_rust::css_pixels::CssPixels::from_raw(x),
            y: libcompositing_rust::css_pixels::CssPixels::from_raw(y),
        };
        let pans_vertically = TouchBehaviors::of_touch_action("pan-y");
        assert!(pans_vertically.allow_pan(point(0, 0), point(5, -900)));
        assert!(!pans_vertically.allow_pan(point(0, 0), point(-900, 5)));
        assert!(TouchBehaviors::ALL.allow_pan(point(0, 0), point(-900, 5)));
        assert!(!NONE.allow_pan(point(0, 0), point(0, 900)));
    }
}
