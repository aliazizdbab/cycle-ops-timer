package com.aliazizdbab.cycleopstimer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aliazizdbab.cycleopstimer.R
import com.aliazizdbab.cycleopstimer.model.PhaseColorTag
import com.aliazizdbab.cycleopstimer.ui.theme.toColor

@Composable
fun PhaseColorTag.localizedName(): String = when (this) {
    PhaseColorTag.GREEN -> stringResource(R.string.color_green)
    PhaseColorTag.AMBER -> stringResource(R.string.color_amber)
    PhaseColorTag.RED -> stringResource(R.string.color_red)
    PhaseColorTag.CYAN -> stringResource(R.string.color_cyan)
    PhaseColorTag.BLUE -> stringResource(R.string.color_blue)
    PhaseColorTag.ORANGE -> stringResource(R.string.color_orange)
    PhaseColorTag.PURPLE -> stringResource(R.string.color_purple)
    PhaseColorTag.TEAL -> stringResource(R.string.color_teal)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhaseColorPicker(
    selected: PhaseColorTag,
    onSelect: (PhaseColorTag) -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PhaseColorTag.entries.forEach { tag ->
            val isSelected = tag == selected
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(tag.toColor())
                    .border(
                        width = if (isSelected) 3.dp else 1.dp,
                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.2f),
                        shape = CircleShape
                    )
                    .clickable { onSelect(tag) },
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = tag.localizedName(),
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
