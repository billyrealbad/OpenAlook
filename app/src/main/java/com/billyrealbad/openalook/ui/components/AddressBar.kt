package com.billyrealbad.openalook.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import com.billyrealbad.openalook.ui.theme.AppAnimation
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Material 3 标准尺寸
private val CompactIconButtonSize = 40.dp  // 紧凑场景下的按钮尺寸
private val CompactIconSize = 20.dp         // 紧凑场景下的图标尺寸
private val AddressBarHeight = 48.dp        // M3 推荐触控高度

/**
 * 地址栏组件
 * 遵循 Material Design 3 规范
 */
@Composable
fun AddressBar(
    currentUrl: String,
    currentTitle: String,
    isLoading: Boolean,
    progress: Int,
    isFocused: Boolean,
    inputText: String,
    onInputChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onSubmit: (String) -> Unit,
    onRefresh: () -> Unit,
    onStopLoading: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    
    // 使用 TextFieldValue 来控制文本和选择状态
    var textFieldValue by remember { mutableStateOf(TextFieldValue(inputText)) }
    
    // 同步外部 inputText 变化
    LaunchedEffect(inputText) {
        if (textFieldValue.text != inputText) {
            textFieldValue = TextFieldValue(
                text = inputText,
                selection = TextRange(inputText.length) // 光标定位到最后
            )
        }
    }
    
    // 聚焦时全选文本
    LaunchedEffect(isFocused) {
        if (isFocused && textFieldValue.text.isNotEmpty()) {
            textFieldValue = textFieldValue.copy(
                selection = TextRange(0, textFieldValue.text.length)
            )
        }
    }
    
    // 进度条动画
    val animatedProgress by animateFloatAsState(
        targetValue = progress / 100f,
        animationSpec = AppAnimation.tweenFast(),
        label = "progress"
    )
    
    // 进度条透明度动画
    val progressAlpha by animateFloatAsState(
        targetValue = if (isLoading && progress < 100) 1f else 0f,
        animationSpec = AppAnimation.tweenFast(),
        label = "progressAlpha"
    )
    
    // 判断是否 HTTPS
    val isSecure = currentUrl.startsWith("https://")
    
    // 非聚焦时显示的文本（网站标题）
    val displayTitle = currentTitle.ifBlank {
        // 如果没有标题，显示简化的 URL
        currentUrl
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .trimEnd('/')
    }
    
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surface)
    ) {
        // 地址栏主体 - M3 SearchBar 风格
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AddressBarHeight)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 安全图标或搜索图标
                IconButton(
                    onClick = {},
                    modifier = Modifier.size(CompactIconButtonSize)
                ) {
                    Icon(
                        imageVector = if (!isFocused && isSecure && currentUrl.isNotBlank())
                            Icons.Outlined.Lock else Icons.Outlined.Search,
                        contentDescription = null,
                        modifier = Modifier.size(CompactIconSize),
                        tint = if (!isFocused && isSecure) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                
                // 输入框/标题显示
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (isFocused) {
                        // 聚焦时：显示可编辑的输入框
                        BasicTextField(
                            value = textFieldValue,
                            onValueChange = { newValue ->
                                textFieldValue = newValue
                                onInputChange(newValue.text)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onFocusChanged { state ->
                                    onFocusChange(state.isFocused)
                                },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            singleLine = true,
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    if (textFieldValue.text.isNotBlank()) {
                                        onSubmit(textFieldValue.text)
                                    }
                                    // 先通知状态变更，再清除焦点
                                    onFocusChange(false)
                                    focusManager.clearFocus()
                                }
                            )
                        )
                        
                        // 占位符
                        if (textFieldValue.text.isEmpty()) {
                            Text(
                                text = "搜索或输入网址",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        // 非聚焦时：显示网站标题（点击可聚焦）
                        Text(
                            text = displayTitle.ifEmpty { "搜索或输入网址" },
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (displayTitle.isEmpty()) 
                                MaterialTheme.colorScheme.onSurfaceVariant
                            else 
                                MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() }
                                ) {
                                    onFocusChange(true)
                                }
                        )
                    }
                }
                
                // 右侧按钮
                if (isFocused) {
                    // 聚焦时：清空按钮
                    AnimatedVisibility(
                        visible = textFieldValue.text.isNotEmpty(),
                        enter = AppAnimation.fadeIn,
                        exit = AppAnimation.fadeOut
                    ) {
                        IconButton(
                            onClick = {
                                textFieldValue = TextFieldValue("")
                                onInputChange("")
                            },
                            modifier = Modifier.size(CompactIconButtonSize)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "清空",
                                modifier = Modifier.size(CompactIconSize),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    // 非聚焦时：刷新/停止按钮
                    AnimatedVisibility(
                        visible = currentUrl.isNotBlank(),
                        enter = AppAnimation.fadeIn,
                        exit = AppAnimation.fadeOut
                    ) {
                        IconButton(
                            onClick = { if (isLoading) onStopLoading() else onRefresh() },
                            modifier = Modifier.size(CompactIconButtonSize)
                        ) {
                            Icon(
                                imageVector = if (isLoading) Icons.Outlined.Close else Icons.Outlined.Refresh,
                                contentDescription = if (isLoading) "停止" else "刷新",
                                modifier = Modifier.size(CompactIconSize),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        
        // 加载进度条 - 叠加在底部，不影响布局
        LinearProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(2.dp)
                .graphicsLayer { alpha = progressAlpha },
            color = MaterialTheme.colorScheme.primary,
            trackColor = Color.Transparent
        )
    }
    
    // 自动获取焦点
    LaunchedEffect(isFocused) {
        if (isFocused) {
            focusRequester.requestFocus()
        }
    }
}
