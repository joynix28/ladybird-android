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

@Composable
fun IconShape.toShape(): Shape = when (this) {
    IconShape.Circle -> CircleShape
    IconShape.Rounded -> RoundedCornerShape(percent = 30)
    IconShape.Square -> RoundedCornerShape(percent = 8)
    IconShape.Cookie -> MaterialShapes.Cookie9Sided.toShape()
    IconShape.Clover -> MaterialShapes.Clover4Leaf.toShape()
    IconShape.Sunny -> MaterialShapes.Sunny.toShape()
}

/** The icon of a site in the shape that the user chose. */
@Composable
fun ShapedSiteIcon(icon: ByteArray?, host: String?, shape: IconShape, size: Dp, modifier: Modifier = Modifier) = Surface(
    modifier = modifier.size(size),
    shape = shape.toShape(),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    Box(contentAlignment = Alignment.Center) {
        // What the shape cuts off has to be a part of the surface, and not of the icon.
        SiteIconImage(icon, host, size = (size * 0.56f).coerceAtLeast(16.dp))
    }
}
