/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! What the user lets sites do, such as to run scripts or to open connections of their own.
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
//! Android has this in the place of `content_blocker`, whose interface to C++ it keeps.

#[cfg(target_os = "android")]
mod ffi;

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
    Scripts,
    ScriptsOfOthers,
    FramesOfOthers,
    FontsOfOthers,
    Calls,
    WebSockets,
    Pings,
}

impl Switch {
    fn from_name(name: &str) -> Option<Self> {
        Some(match name {
            "unencrypted" => Self::Unencrypted,
            "scripts" => Self::Scripts,
            "scripts-of-others" => Self::ScriptsOfOthers,
            "frames-of-others" => Self::FramesOfOthers,
            "fonts-of-others" => Self::FontsOfOthers,
            "calls" => Self::Calls,
            "websockets" => Self::WebSockets,
            "pings" => Self::Pings,
            _ => return None,
        })
    }
}

#[derive(Debug, Default, PartialEq)]
struct SiteRules {
    /// Whether something is allowed, for the sites that the user said so for, and for all others under no name.
    switches: HashMap<(Switch, Option<String>), bool>,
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
            let site = words.next().map(str::to_ascii_lowercase);
            if matches!(state, "on" | "off") && words.next().is_none() {
                rules.switches.insert((switch, site), state == "on");
            }
        }
        rules
    }

    /// The user's choice for the host or for the closest site that the host is a part of, or else that for all sites.
    fn allows(&self, switch: Switch, host: Option<&str>) -> bool {
        let mut site = host.map(str::to_ascii_lowercase);
        while let Some(name) = site {
            if let Some(allowed) = self.switches.get(&(switch, Some(name.clone()))) {
                return *allowed;
            }
            site = name.split_once('.').map(|(_, parent)| parent.to_owned());
        }
        self.switches.get(&(switch, None)).copied().unwrap_or(true)
    }

    fn blocks(&self, url: &Url, source: Option<&Url>, kind: &str) -> bool {
        match kind {
            "document" => {
                url.scheme() == "http"
                    && !is_on_local_network(url)
                    && !self.allows(Switch::Unencrypted, url.serialized_host())
            }
            "script" => is_of_others(url, source) && !self.allows(Switch::ScriptsOfOthers, host_of(source)),
            "subdocument" => is_of_others(url, source) && !self.allows(Switch::FramesOfOthers, host_of(source)),
            "font" => is_of_others(url, source) && !self.allows(Switch::FontsOfOthers, host_of(source)),
            "websocket" => !self.allows(Switch::WebSockets, host_of(source)),
            "ping" => !self.allows(Switch::Pings, host_of(source)),
            _ => false,
        }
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
    fn other_lines_count_for_nothing() {
        let lines = "scripts\nscripts maybe\nsmells off\nscripts off a.com b.com\n\n||ads.example.com^\n";
        assert_eq!(SiteRules::from_lines(lines), SiteRules::default());
    }
}
