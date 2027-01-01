/*
 * Copyright (c) 2027-present, the Ladybird developers.
 *
 * SPDX-License-Identifier: BSD-2-Clause
 */

//! Reads the list of fonts of Android, `/system/etc/fonts.xml`: the files of each named family, the names that stand for
//! another family, and the families that the system falls back to, in its order.
//!
//! NB: The functions of the NDK that match fonts answer from a list that only a process with a Java runtime has, and the
//!     font service runs without one. Skia reads the same file for the same reason.

/// A font file that a family lists for a weight and a slope.
#[derive(Clone, Debug, PartialEq, Eq)]
pub(super) struct ListedFont {
    pub(super) file_name: String,
    pub(super) ttc_index: u32,
    pub(super) weight: u16,
    pub(super) is_italic: bool,
}

#[derive(Debug, Default, PartialEq, Eq)]
pub(super) struct ListedFamily {
    /// Lowercase. A family without a name is one that the system falls back to.
    pub(super) name: Option<String>,
    pub(super) is_emoji: bool,
    pub(super) fonts: Vec<ListedFont>,
}

impl ListedFamily {
    /// The font that is closest to a style. A slope that matches counts for more than any weight.
    pub(super) fn font_for_style(&self, weight: u16, is_italic: bool) -> Option<&ListedFont> {
        self.fonts
            .iter()
            .min_by_key(|font| (font.is_italic != is_italic, font.weight.abs_diff(weight)))
    }
}

#[derive(Debug, Default, PartialEq, Eq)]
pub(super) struct FontList {
    families: Vec<ListedFamily>,
    /// The name that stands for a family, and the name of that family. Both are lowercase.
    aliases: Vec<(String, String)>,
}

/// The family of Android for a generic family of CSS that the list of fonts does not name.
fn android_name_for_generic_family(name: &str) -> Option<&'static str> {
    Some(match name {
        "system-ui" | "ui-sans-serif" | "ui-rounded" | "-apple-system" | "blinkmacsystemfont" => "sans-serif",
        "ui-serif" | "fangsong" | "math" | "fantasy" => "serif",
        "ui-monospace" => "monospace",
        _ => return None,
    })
}

impl FontList {
    pub(super) fn parse(xml: &str) -> Self {
        let mut list = Self::default();
        let mut family: Option<ListedFamily> = None;
        let mut font: Option<ListedFont> = None;
        for token in Tokens(xml) {
            match token {
                Token::Start(tag) => match tag.name {
                    "family" => {
                        family = Some(ListedFamily {
                            name: tag.attribute("name").map(str::to_ascii_lowercase),
                            is_emoji: tag.attribute("lang").is_some_and(|language| {
                                language
                                    .split([',', ' '])
                                    .any(|tag| tag.eq_ignore_ascii_case("und-zsye"))
                            }),
                            fonts: Vec::new(),
                        });
                    }
                    // NB: Some fonts stand in only for the text of one named family, such as a serif font for serif text.
                    //     Without them, the family still has the fonts for any text.
                    "font" if tag.attribute("fallbackFor").is_none() => {
                        font = Some(ListedFont {
                            file_name: String::new(),
                            ttc_index: tag.attribute("index").and_then(|index| index.parse().ok()).unwrap_or(0),
                            weight: tag
                                .attribute("weight")
                                .and_then(|weight| weight.parse().ok())
                                .unwrap_or(400),
                            is_italic: tag.attribute("style") == Some("italic"),
                        });
                    }
                    "alias" => {
                        if let (Some(name), Some(to)) = (tag.attribute("name"), tag.attribute("to")) {
                            list.aliases.push((name.to_ascii_lowercase(), to.to_ascii_lowercase()));
                        }
                    }
                    _ => {}
                },
                Token::Text(text) => {
                    if let Some(font) = &mut font
                        && font.file_name.is_empty()
                    {
                        font.file_name = text.trim().to_owned();
                    }
                }
                Token::End("font") => {
                    // NB: A file name with a slash would leave the directory of the fonts.
                    if let (Some(font), Some(family)) = (font.take(), &mut family)
                        && !font.file_name.is_empty()
                        && !font.file_name.contains('/')
                    {
                        family.fonts.push(font);
                    }
                }
                Token::End("family") => {
                    if let Some(family) = family.take().filter(|family| !family.fonts.is_empty()) {
                        list.families.push(family);
                    }
                }
                Token::End(_) => {}
            }
        }
        list
    }

    /// The family that a name names, by itself or as another name for it, in any case.
    pub(super) fn family(&self, name: &str) -> Option<&ListedFamily> {
        let name = name.to_ascii_lowercase();
        let named = |name: &str| self.families.iter().find(|family| family.name.as_deref() == Some(name));
        let aliased = |name: &str| {
            self.aliases
                .iter()
                .find(|(alias, _)| alias == name)
                .and_then(|(_, to)| named(to))
        };
        named(&name)
            .or_else(|| aliased(&name))
            .or_else(|| named(android_name_for_generic_family(&name)?))
    }

    /// The families to look in for a character that the fonts of a page do not have, in order.
    pub(super) fn fallback_families(&self, prefer_color_emoji: bool) -> impl Iterator<Item = &ListedFamily> {
        let emoji = self.families.iter().filter(|family| family.is_emoji);
        let default = self.family("sans-serif").into_iter();
        let others = self
            .families
            .iter()
            .filter(|family| family.name.is_none() && !family.is_emoji);
        // A digit has an emoji glyph as well, so color emoji go last unless text asks for them.
        let (first, last) = if prefer_color_emoji {
            (Some(emoji), None)
        } else {
            (None, Some(emoji))
        };
        first
            .into_iter()
            .flatten()
            .chain(default)
            .chain(others)
            .chain(last.into_iter().flatten())
    }
}

#[derive(Debug, PartialEq, Eq)]
struct StartTag<'a> {
    name: &'a str,
    attributes: Vec<(&'a str, &'a str)>,
}

impl<'a> StartTag<'a> {
    fn attribute(&self, name: &str) -> Option<&'a str> {
        self.attributes
            .iter()
            .find(|(attribute, _)| *attribute == name)
            .map(|(_, value)| *value)
    }

    /// The tag from what is between its angle brackets.
    fn parse(content: &'a str) -> Self {
        let content = content.trim_end_matches('/').trim();
        let (name, mut rest) = content.split_once(char::is_whitespace).unwrap_or((content, ""));
        let mut attributes = Vec::new();
        while let Some((attribute, after_name)) = rest.split_once('=') {
            let after_name = after_name.trim_start();
            let Some(quote) = after_name.chars().next().filter(|quote| matches!(quote, '"' | '\'')) else {
                break;
            };
            let Some((value, after_value)) = after_name[1..].split_once(quote) else {
                break;
            };
            attributes.push((attribute.trim(), value));
            rest = after_value;
        }
        Self { name, attributes }
    }
}

#[derive(Debug, PartialEq, Eq)]
enum Token<'a> {
    Start(StartTag<'a>),
    End(&'a str),
    Text(&'a str),
}

/// The tags and the text of XML, as far as the list of fonts uses it. The list comes with the system, so what is not
/// well formed only ends the list.
struct Tokens<'a>(&'a str);

impl<'a> Iterator for Tokens<'a> {
    type Item = Token<'a>;

    fn next(&mut self) -> Option<Token<'a>> {
        loop {
            let Some(after_bracket) = self.0.strip_prefix('<') else {
                let end = self.0.find('<').unwrap_or(self.0.len());
                let (text, rest) = self.0.split_at(end);
                self.0 = rest;
                if text.trim().is_empty() {
                    if rest.is_empty() {
                        return None;
                    }
                    continue;
                }
                return Some(Token::Text(text));
            };
            if let Some(comment) = after_bracket.strip_prefix("!--") {
                self.0 = comment.split_once("-->").map_or("", |(_, rest)| rest);
                continue;
            }
            let Some((content, rest)) = after_bracket.split_once('>') else {
                self.0 = "";
                return None;
            };
            self.0 = rest;
            if content.starts_with(['?', '!']) {
                continue;
            }
            if let Some(name) = content.strip_prefix('/') {
                return Some(Token::End(name.trim()));
            }
            return Some(Token::Start(StartTag::parse(content)));
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const LIST: &str = r#"<?xml version="1.0" encoding="utf-8"?>
        <!-- <family name="commented-out"><font>None.ttf</font></family> -->
        <familyset version="23">
            <family name="sans-serif">
                <font weight="400" style="normal">Roboto-Regular.ttf
                    <axis tag="wght" stylevalue="400" />
                </font>
                <font weight="700" style="normal">Roboto-Bold.ttf</font>
                <font weight="400" style="italic">Roboto-Italic.ttf</font>
            </family>
            <alias name="Arial" to="sans-serif" />
            <alias name="sans-serif-medium" to="sans-serif" weight="500" />
            <family name='serif'><font supportedAxes="wght">NotoSerif-Regular.ttf</font></family>
            <family name="monospace"><font>DroidSansMono.ttf</font></family>
            <family name="empty"></family>
            <family lang="und-Arab" variant="elegant"><font weight="400">NotoNaskhArabic-Regular.ttf</font></family>
            <family lang="ja">
                <font weight="400" style="normal" index="0">NotoSansCJK-Regular.ttc</font>
                <font weight="400" index="1" fallbackFor="serif">NotoSerifCJK-Regular.ttc</font>
            </family>
            <family lang="und-Zsye"><font weight="400">NotoColorEmoji.ttf</font></family>
            <family lang="und-Outside"><font>../../etc/passwd.ttf</font></family>
            <family lang="und-Zsym"><font>NotoSansSymbols.ttf</font></family>
        </familyset>"#;

    fn file_names<'a>(families: impl Iterator<Item = &'a ListedFamily>) -> Vec<&'a str> {
        families.map(|family| family.fonts[0].file_name.as_str()).collect()
    }

    #[test]
    fn finds_a_family_by_any_of_its_names() {
        let list = FontList::parse(LIST);
        let file_name = |name: &str| list.family(name).map(|family| family.fonts[0].file_name.as_str());
        assert_eq!(file_name("sans-serif"), Some("Roboto-Regular.ttf"));
        assert_eq!(file_name("Sans-Serif"), Some("Roboto-Regular.ttf"));
        assert_eq!(file_name("arial"), Some("Roboto-Regular.ttf"));
        assert_eq!(file_name("system-ui"), Some("Roboto-Regular.ttf"));
        assert_eq!(file_name("serif"), Some("NotoSerif-Regular.ttf"));
        assert_eq!(file_name("ui-monospace"), Some("DroidSansMono.ttf"));
        assert_eq!(file_name("empty"), None);
        assert_eq!(file_name("commented-out"), None);
        assert_eq!(file_name("Comic Sans MS"), None);
    }

    #[test]
    fn chooses_the_font_that_is_closest_to_a_style() {
        let list = FontList::parse(LIST);
        let family = list.family("sans-serif").unwrap();
        let file_name = |weight, is_italic| family.font_for_style(weight, is_italic).unwrap().file_name.as_str();
        assert_eq!(file_name(400, false), "Roboto-Regular.ttf");
        assert_eq!(file_name(500, false), "Roboto-Regular.ttf");
        assert_eq!(file_name(900, false), "Roboto-Bold.ttf");
        assert_eq!(file_name(900, true), "Roboto-Italic.ttf");
    }

    #[test]
    fn falls_back_in_the_order_of_the_list() {
        let list = FontList::parse(LIST);
        assert_eq!(
            file_names(list.fallback_families(false)),
            [
                "Roboto-Regular.ttf",
                "NotoNaskhArabic-Regular.ttf",
                "NotoSansCJK-Regular.ttc",
                "NotoSansSymbols.ttf",
                "NotoColorEmoji.ttf",
            ]
        );
        assert_eq!(file_names(list.fallback_families(true))[0], "NotoColorEmoji.ttf");
    }

    #[test]
    fn leaves_out_fonts_for_the_text_of_one_family() {
        let list = FontList::parse(LIST);
        let japanese = list
            .fallback_families(false)
            .find(|family| family.fonts[0].file_name.starts_with("NotoSansCJK"))
            .unwrap();
        assert_eq!(japanese.fonts.len(), 1);
    }

    #[test]
    fn leaves_out_files_outside_the_directory_of_the_fonts() {
        let list = FontList::parse(LIST);
        assert!(
            list.fallback_families(true)
                .flat_map(|family| &family.fonts)
                .all(|font| !font.file_name.contains('/'))
        );
    }

    #[test]
    fn takes_a_list_that_is_cut_off() {
        for end in 0..LIST.len() {
            if LIST.is_char_boundary(end) {
                let _ = FontList::parse(&LIST[..end]);
            }
        }
        assert_eq!(FontList::parse(""), FontList::default());
        assert_eq!(FontList::parse("not a list"), FontList::default());
    }
}
