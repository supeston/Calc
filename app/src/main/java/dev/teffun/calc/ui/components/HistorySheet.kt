package dev.teffun.calc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.teffun.calc.R
import dev.teffun.calc.data.HistoryEntry
import dev.teffun.calc.ui.icons.CalcIcons
import dev.teffun.calc.ui.theme.CalcPalette

@Composable
fun HistorySheet(
    history: List<HistoryEntry>,
    onDismiss: () -> Unit,
    onSelectEntry: (HistoryEntry, Boolean) -> Unit,
    onDeleteEntry: (Long) -> Unit,
    onClearAll: () -> Unit,
    onSteps: ((HistoryEntry) -> Unit)? = null
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = CalcPalette.DisplaySurface,
        contentColor = CalcPalette.TextPrimary,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 14.dp, bottom = 6.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(CalcPalette.Hairline)
            )
        }
    ) {
        HistorySheetContent(
            history = history,
            onSelectEntry = onSelectEntry,
            onDeleteEntry = onDeleteEntry,
            onClearAll = onClearAll,
            onSteps = onSteps
        )
    }
}

@Composable
fun HistorySheetContent(
    history: List<HistoryEntry>,
    onSelectEntry: (HistoryEntry, Boolean) -> Unit,
    onDeleteEntry: (Long) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
    onSteps: ((HistoryEntry) -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.history_title),
                color = CalcPalette.TextPrimary,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = FontFamily.Default,
                    fontWeight = FontWeight.Medium
                )
            )
            if (history.isNotEmpty()) {
                TextButton(onClick = onClearAll) {
                    Text(
                        text = stringResource(R.string.history_clear),
                        color = CalcPalette.TextSecondary,
                        style = TextStyle(
                            fontFamily = FontFamily.Default,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }
        }

        if (history.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 44.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(MaterialShapes.Cookie9Sided.toShape())
                        .background(CalcPalette.CardContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = CalcIcons.History,
                        contentDescription = null,
                        tint = CalcPalette.TextMuted,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.history_empty),
                    color = CalcPalette.TextSecondary,
                    style = TextStyle(
                        fontFamily = FontFamily.Default,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                itemsIndexed(history, key = { _, item -> item.id }) { index, entry ->
                    SegmentedListItem(
                        onClick = { onSelectEntry(entry, true) },
                        shapes = ListItemDefaults.segmentedShapes(index = index, count = history.size),
                        colors = ListItemDefaults.colors(
                            containerColor = CalcPalette.CardContainerHigh,
                            contentColor = CalcPalette.TextPrimary
                        ),
                        supportingContent = {
                            Text(
                                text = entry.expression,
                                color = CalcPalette.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable {
                                    if (onSteps == null) onSelectEntry(entry, false) else onSteps(entry)
                                }.padding(vertical = 4.dp),
                                style = TextStyle(
                                    fontFamily = FontFamily.Default,
                                    fontSize = 14.sp,
                                    fontFeatureSettings = "tnum, lnum"
                                )
                            )
                        },
                        trailingContent = {
                            IconButton(onClick = { onDeleteEntry(entry.id) }) {
                                Icon(
                                    imageVector = CalcIcons.Trash,
                                    contentDescription = stringResource(R.string.cd_delete_entry),
                                    tint = CalcPalette.TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (entry.isRounded) {
                                Text(
                                    text = "≈",
                                    color = CalcPalette.TextMuted,
                                    style = TextStyle(
                                        fontFamily = FontFamily.Default,
                                        fontSize = 19.sp
                                    )
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = entry.result,
                                color = CalcPalette.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    fontFamily = FontFamily.Default,
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum, lnum"
                                )
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}
