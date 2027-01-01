package io.github.joynix28.browser.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.settings.IconShape
import io.github.joynix28.browser.ui.theme.SmoothCornerShape

@Composable
fun IconShape.toShape(size: Dp): Shape = when (this) {
    IconShape.Circle -> CircleShape
    IconShape.Rounded -> SmoothCornerShape(size * 0.28f)
    IconShape.Square -> SmoothCornerShape(size * 0.08f)
    IconShape.Cookie -> MaterialShapes.Cookie9Sided.toShape()
    IconShape.Clover -> MaterialShapes.Clover4Leaf.toShape()
    IconShape.Sunny -> MaterialShapes.Sunny.toShape()
}
