/*
 * Copyright (c) 2027-present, joynix28.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! Finds the rules that a request can match at all.
//!
//! An extension that blocks advertising has tens of thousands of rules, and a page makes hundreds of requests, each of which goes
//! through the rules up to three times. Nearly all of these rules are about one domain, or have a word in their filter that the URL
//! has to have as well. So each rule is filed under one such thing, and a request only looks at the few rules that are filed under
//! what it has. What is left over is checked for every request.
//!
//! The index only ever leaves out rules that cannot match. Whether one does is for `Rule::matches()` to say.

use std::cmp::Reverse;
use std::collections::HashMap;
use std::hash::{BuildHasher, RandomState};

use serde_json::Value;

use super::{Request, Rule};

/// Words that URLs have all the time. A rule is only filed under one of them if its filter has no other.
const COMMON_WORDS: &[&str] = &[
    "http", "https", "www", "com", "net", "org", "js", "html", "htm", "php", "css", "png", "jpg", "gif", "svg", "1",
    "2f", "3a", "3d",
];

pub struct RuleIndex {
    hasher: RandomState,
    /// The hash of what a rule is filed under, and the number of the rule, in order. Two things that have the same hash only
    /// bring up a rule too many.
    places: Vec<(u64, u32)>,
    /// The rules that every request has to be checked for.
    others: Vec<u32>,
}

/// What kind of thing a rule is filed under.
#[derive(Clone, Copy, Hash)]
enum Kind {
    /// The domain that a request goes to.
    Domain,
    /// A word of the URL.
    Word,
    /// The domain that a request comes from.
    Initiator,
}

/// What a rule is filed under.
enum Place<'a> {
    Domains(Vec<String>),
    Words(Vec<String>),
    Initiators(Vec<&'a str>),
    Others,
}

fn is_word_byte(byte: u8) -> bool {
    byte.is_ascii_alphanumeric()
}

/// The words of a text, which is in lower case.
fn words_of(text: &str) -> impl Iterator<Item = &str> {
    text.split(|character: char| !u8::try_from(character).is_ok_and(is_word_byte))
        .filter(|word| !word.is_empty())
}

/// The domain and each of those above it: "a.b.example", "b.example" and "example".
fn domains_above(host: &str) -> impl Iterator<Item = &str> {
    std::iter::successors(Some(host), |host| host.split_once('.').map(|(_, above)| above))
}

/// The domain that the host of every URL has to be in for a filter such as "||example.com^" to match.
fn domain_of_filter(filter: &str) -> Option<String> {
    let rest = filter.strip_prefix("||")?;
    let end = rest.find(|character: char| !(character.is_ascii_alphanumeric() || ".-_".contains(character)))?;
    // NB: The host ends where one of these matches, as no host has any of them in it. Without one, "||example.com" also
    //     stands for "example.community".
    if !matches!(rest.as_bytes()[end], b'^' | b'/' | b':') {
        return None;
    }
    let domain = &rest[..end];
    let is_domain = !domain.is_empty() && !domain.starts_with('.') && !domain.ends_with('.');
    is_domain.then(|| domain.to_ascii_lowercase())
}

/// The words of a filter that are whole words in every URL that it matches: those with something on both sides that is none of a
/// word and that the URL has too.
fn words_of_filter(filter: &str) -> Vec<String> {
    let is_anchored = filter.starts_with('|');
    let pattern = filter.trim_start_matches('|').to_ascii_lowercase();
    let bytes = pattern.as_bytes();
    let mut words = Vec::new();
    let mut start = 0;
    while start < bytes.len() {
        if !is_word_byte(bytes[start]) {
            start += 1;
            continue;
        }
        let end = bytes[start..]
            .iter()
            .position(|&byte| !is_word_byte(byte))
            .map_or(bytes.len(), |length| start + length);
        let begins = if start == 0 {
            is_anchored
        } else {
            bytes[start - 1] != b'*'
        };
        // NB: A "|" at the end stands for the end of the URL, and one elsewhere for itself, which is no part of a word either.
        let ends = end < bytes.len() && bytes[end] != b'*';
        if begins && ends {
            words.push(pattern[start..end].to_owned());
        }
        start = end;
    }
    words
}

fn strings<'a>(condition: &'a Value, key: &str) -> Option<Vec<&'a str>> {
    let values = condition[key].as_array()?;
    Some(values.iter().filter_map(Value::as_str).collect())
}

fn place_of(rule: &Rule) -> Place<'_> {
    let condition = &rule.raw["condition"];
    if let Some(domains) = strings(condition, "requestDomains") {
        return Place::Domains(domains.into_iter().map(str::to_owned).collect());
    }
    if let Some(filter) = condition["urlFilter"].as_str() {
        if let Some(domain) = domain_of_filter(filter) {
            return Place::Domains(vec![domain]);
        }
        let words = words_of_filter(filter);
        if !words.is_empty() {
            return Place::Words(words);
        }
    }
    match strings(condition, "initiatorDomains") {
        Some(domains) => Place::Initiators(domains),
        None => Place::Others,
    }
}

impl RuleIndex {
    /// Takes the rules in the order that they are evaluated in, and numbers them by it.
    pub fn new<'a>(rules: impl Iterator<Item = &'a Rule>) -> Self {
        let mut index = Self {
            hasher: RandomState::new(),
            places: Vec::new(),
            others: Vec::new(),
        };
        let mut by_filter_words = Vec::new();
        let mut uses: HashMap<String, usize> = HashMap::new();
        for (number, rule) in rules.enumerate() {
            let number = u32::try_from(number).expect("There are fewer rules than that");
            match place_of(rule) {
                Place::Domains(domains) => domains
                    .iter()
                    .for_each(|domain| index.file(number, Kind::Domain, domain)),
                Place::Initiators(domains) => domains
                    .iter()
                    .for_each(|domain| index.file(number, Kind::Initiator, domain)),
                Place::Words(words) => {
                    for word in &words {
                        *uses.entry(word.clone()).or_default() += 1;
                    }
                    by_filter_words.push((number, words));
                }
                Place::Others => index.others.push(number),
            }
        }
        // A rule is best filed under the word that the fewest others have, and under the longest one of those.
        let cost = |word: &&String| {
            let is_common = COMMON_WORDS.contains(&word.as_str());
            (is_common, uses[*word], Reverse(word.len()))
        };
        for (number, words) in &by_filter_words {
            let rarest = words.iter().min_by_key(cost).expect("Each of these has a word");
            index.file(*number, Kind::Word, rarest);
        }
        index.places.sort_unstable();
        index.places.shrink_to_fit();
        index
    }

    fn file(&mut self, number: u32, kind: Kind, name: &str) {
        self.places.push((self.hasher.hash_one((kind, name)), number));
    }

    fn filed_under(&self, kind: Kind, name: &str) -> impl Iterator<Item = u32> {
        let hash = self.hasher.hash_one((kind, name));
        let start = self.places.partition_point(|place| place.0 < hash);
        self.places[start..]
            .iter()
            .take_while(move |place| place.0 == hash)
            .map(|place| place.1)
    }

    /// The numbers of the rules to check for a request, in order.
    pub fn candidates(&self, request: &Request) -> Vec<u32> {
        let mut found = self.others.clone();
        if let Some(host) = request.url.serialized_host() {
            found.extend(domains_above(host).flat_map(|domain| self.filed_under(Kind::Domain, domain)));
        }
        if let Some(host) = request.initiator.as_ref().and_then(|url| url.serialized_host()) {
            found.extend(domains_above(host).flat_map(|domain| self.filed_under(Kind::Initiator, domain)));
        }
        let url = request.url.as_str().to_ascii_lowercase();
        found.extend(words_of(&url).flat_map(|word| self.filed_under(Kind::Word, word)));
        found.sort_unstable();
        found.dedup();
        found
    }
}

#[cfg(test)]
mod tests {
    use super::super::{Rules, separator};
    use super::*;
    use serde_json::json;

    #[test]
    fn filters_with_a_whole_host_are_about_its_domain() {
        let domain = |filter| domain_of_filter(filter);
        assert_eq!(domain("||ads.Example.com^").as_deref(), Some("ads.example.com"));
        assert_eq!(domain("||example.com/ads/").as_deref(), Some("example.com"));
        assert_eq!(domain("||example.com:8080/").as_deref(), Some("example.com"));
        for filter in [
            "||example.com",
            "||example.",
            "||ads.*^",
            "||.example.com^",
            "|https://example.com/",
            "example.com^",
            "||example.com|",
        ] {
            assert_eq!(domain(filter), None, "{filter}");
        }
    }

    #[test]
    fn only_whole_words_of_a_filter_count() {
        assert_eq!(words_of_filter("/banner/ads-"), ["banner", "ads"]);
        assert_eq!(words_of_filter("banner/ads"), Vec::<String>::new());
        assert_eq!(words_of_filter("||ads."), ["ads"]);
        assert_eq!(words_of_filter("*track*pixel^"), Vec::<String>::new());
        assert_eq!(words_of_filter("&AD_type=|"), ["ad", "type"]);
        assert_eq!(words_of_filter("-ad|"), ["ad"]);
        assert_eq!(words_of_filter("*%2Fads.net%2Fpixel%3F"), ["2fads", "net", "2fpixel"]);
    }

    // The index must never hide a rule that matches, so this compares it to looking at all of them.
    #[test]
    fn the_index_finds_what_all_rules_find() {
        let filters = [
            "||ads.example^",
            "||example",
            "||ads.",
            "/banner/",
            "banner",
            "-ad|",
            "|https://cdn.",
            "^track^",
            "*pixel*.gif",
            ".gif?",
            "a^b",
            "%2Fad%2F",
            "||ads.example/x|",
            "||EXAMPLE.net/Path",
            "&ad=",
            "_ad_",
            "://ads.",
            "||cdn.ads.example:8443^",
            "|http",
            "ad",
            "||1.2^",
            "||2.3.4^",
        ];
        let mut rules = Vec::new();
        for filter in filters {
            for sensitive in [false, true] {
                rules.push(json!({ "urlFilter": filter, "isUrlFilterCaseSensitive": sensitive }));
            }
        }
        rules.push(json!({ "requestDomains": ["example.net", "ads.example"] }));
        rules.push(json!({ "initiatorDomains": ["page.example"] }));
        rules.push(json!({ "initiatorDomains": ["page.example"], "urlFilter": "pixel" }));
        rules.push(json!({ "regexFilter": "ad[0-9]" }));
        rules.push(json!({ "excludedRequestDomains": ["ads.example"] }));
        let add: Vec<_> = rules
            .into_iter()
            .enumerate()
            .map(|(index, condition)| json!({ "id": index + 1, "action": { "type": "block" }, "condition": condition }))
            .collect();
        let mut all = Rules::new(None);
        all.handle("updateSessionRules", &[json!({ "addRules": add })]).unwrap();

        let urls = [
            "https://ads.example/banner/x.gif?a=1&ad=2",
            "https://www.ads.example/",
            "https://example.net/Path",
            "https://example.community/",
            "https://cdn.ads.example:8443/a/b",
            "https://cdn.site.example/track/",
            "http://site.example/x-ad",
            "http://1.2.3.4/",
            "http://4.1.2/",
            "https://x.example/%2fad%2f",
            "https://x.example/a_ad_b",
            "https://x.example/pixel/1.gif",
            "https://x.example/Banner",
            "https://[::1]/ad7",
            "https://notads.example/",
            "https://ads.example/x",
            "https://x.example/a;b",
            "https://x.example/bannering/",
        ];
        for url in urls {
            for initiator in [
                None,
                Some("https://page.example/"),
                Some("https://sub.page.example/"),
                Some("https://other.example/"),
            ] {
                let request = Request::new(url, "GET", "script", initiator, 1).unwrap();
                let matching = |rule: &&Rule| rule.matches(&request, &mut None);
                let expected: Vec<_> = all.all().filter(matching).map(|rule| rule.id).collect();
                let found: Vec<_> = all.candidates(&request).filter(matching).map(|rule| rule.id).collect();
                assert_eq!(found, expected, "{url} from {initiator:?}");
            }
        }
    }

    #[test]
    fn a_request_leaves_out_most_rules() {
        let add: Vec<_> = (1..=4000)
            .map(|id| json!({ "id": id, "action": { "type": "block" }, "condition": { "urlFilter": format!("||tracker{id}.example^") } }))
            .collect();
        let mut all = Rules::new(None);
        all.handle("updateSessionRules", &[json!({ "addRules": add })]).unwrap();
        let request = Request::new("https://www.tracker7.example/x.js", "GET", "script", None, 1).unwrap();
        assert_eq!(all.candidates(&request).map(|rule| rule.id).collect::<Vec<_>>(), [7]);
    }

    #[test]
    fn separators_are_no_part_of_a_word() {
        assert!(
            (0..=127u8)
                .filter(|&byte| separator(byte))
                .all(|byte| !is_word_byte(byte))
        );
    }
}
