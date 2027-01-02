// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.settings

import kotlinx.serialization.Serializable

/** A color that stands for what something is about, by its place on the color wheel. */
@Serializable
enum class Tone(val hue: Float) { Sea(238f), Lagoon(200f), Kelp(150f), Sand(82f), Coral(28f), Orchid(325f), Violet(292f) }
