package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.EditorTab
import com.example.ui.theme.StudioCodeTextStyle
import com.example.ui.viewmodel.DropTarget
import com.example.ui.viewmodel.StudioViewModel

@Composable
fun CodeEditorPane(
    activeTab: EditorTab,
    htmlCode: String,
    cssCode: String,
    jsCode: String,
    compiledHtml: String,
    isAutoCompileEnabled: Boolean,
    isDropHovered: Boolean,
    onSelectTab: (EditorTab) -> Unit,
    onHtmlChange: (String) -> Unit,
    onCssChange: (String) -> Unit,
    onJsChange: (String) -> Unit,
    onInsertSnippet: (String) -> Unit,
    onImportFileClick: () -> Unit,
    onToggleAutoCompile: () -> Unit,
    onRunNow: () -> Unit,
    onBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeCode = when (activeTab) {
        EditorTab.HTML -> htmlCode
        EditorTab.CSS -> cssCode
        EditorTab.JS -> jsCode
        EditorTab.OUTPUT -> compiledHtml
    }
    val lineCount = activeCode.count { it == '\n' } + 1

    Surface(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                onBoundsChanged(coords.boundsInWindow())
            },
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (isDropHovered) 2.dp else 1.dp,
            color = if (isDropHovered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top language tabs & actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorTab.entries.forEach { tab ->
                            FilterChip(
                                selected = activeTab == tab,
                                onClick = { onSelectTab(tab) },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("tab_${tab.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AssistChip(
                            onClick = onImportFileClick,
                            label = { Text("Import", style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.FileUpload,
                                    contentDescription = "Import HTML, CSS, or JS file",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("import_code_button")
                        )

                        FilledTonalButton(
                            onClick = onRunNow,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("run_code_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Run scene",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Run", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                // Quick Three.js snippet toolbar + Auto-compile toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = isAutoCompileEnabled,
                        onClick = onToggleAutoCompile,
                        label = { Text("Live", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = "Toggle real-time auto compile",
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.secondary
                        )
                    )

                    if (activeTab == EditorTab.JS) {
                        SnippetChip("+ Cube") {
                            onInsertSnippet(
                                "const newCube = new THREE.Mesh(new THREE.BoxGeometry(1,1,1), new THREE.MeshStandardMaterial({color:0xf59e0b}));\nscene.add(newCube);"
                            )
                        }
                        SnippetChip("+ Sphere") {
                            onInsertSnippet(
                                "const orb = new THREE.Mesh(new THREE.SphereGeometry(0.6,24,24), new THREE.MeshStandardMaterial({color:0x22d3ee,metalness:0.5,roughness:0.2}));\nscene.add(orb);"
                            )
                        }
                        SnippetChip("+ Light") {
                            onInsertSnippet(
                                "const spot = new THREE.PointLight(0xa78bfa, 2, 25);\nspot.position.set(2, 4, 3);\nscene.add(spot);"
                            )
                        }
                    } else if (activeTab == EditorTab.OUTPUT) {
                        Text(
                            text = "Single-File Output • ${StudioViewModel.formatBytes(compiledHtml.toByteArray().size.toLong())} (Read-only)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Line-numbered monospace editor
                val vScroll = rememberScrollState()
                val hScroll = rememberScrollState()
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .verticalScroll(vScroll)
                        .padding(vertical = 10.dp)
                ) {
                    // Line gutter
                    Column(
                        modifier = Modifier
                            .padding(start = 10.dp, end = 8.dp)
                            .width(34.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        for (line in 1..lineCount.coerceAtMost(2000)) {
                            Text(
                                text = line.toString(),
                                style = StudioCodeTextStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(hScroll)
                            .padding(end = 16.dp)
                    ) {
                        BasicTextField(
                            value = activeCode,
                            onValueChange = { updated ->
                                when (activeTab) {
                                    EditorTab.HTML -> onHtmlChange(updated)
                                    EditorTab.CSS -> onCssChange(updated)
                                    EditorTab.JS -> onJsChange(updated)
                                    EditorTab.OUTPUT -> Unit
                                }
                            },
                            readOnly = activeTab == EditorTab.OUTPUT,
                            textStyle = StudioCodeTextStyle.copy(
                                color = MaterialTheme.colorScheme.onBackground
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth()
                                .testTag("code_editor_input")
                        )
                    }
                }
            }

            // Drop target feedback banner
            AnimatedVisibility(
                visible = isDropHovered,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Text(
                        text = "Drop asset here to insert Three.js code",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SnippetChip(label: String, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            labelColor = MaterialTheme.colorScheme.onSurface
        )
    )
}
