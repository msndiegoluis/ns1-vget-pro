package com.ns1.vget.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.CheckCircle
import com.ns1.vget.ui.theme.SuccessGreen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ns1.vget.DownloadState
import com.ns1.vget.ui.MainViewModel
import com.ns1.vget.ui.VGetUiState
import com.ns1.vget.R

@Composable
fun DownloadScreen(viewModel: MainViewModel) {
    val url by viewModel.downloadUrl.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val isValidUrl by viewModel.isValidUrl.collectAsState()
    val clipboardManager = LocalClipboardManager.current

    // Cor dinâmica para o botão: fica "cheia" apenas quando há um link válido
    // (sincronizado com o botão de download)
    val buttonColor by animateColorAsState(
        targetValue = if (isValidUrl) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
        animationSpec = tween(400),
        label = "btn_color"
    )

    val contentColor by animateColorAsState(
        targetValue = if (isValidUrl) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
        animationSpec = tween(400),
        label = "btn_content_color"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(48.dp))
        
        // Brand Header (Polição)
        Surface(
            modifier = Modifier.size(90.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            shadowElevation = 8.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(45.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.app_name_pro),
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                letterSpacing = (-1).sp
            )
        )
        Text(
            text = stringResource(R.string.app_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        )

        Spacer(modifier = Modifier.height(48.dp))

        // Input Field Section (Mais limpo e moderno)
        OutlinedTextField(
            value = url,
            onValueChange = { viewModel.setUrl(it) },
            modifier = Modifier
                .fillMaxWidth()
                .shadow(2.dp, RoundedCornerShape(24.dp)),
            placeholder = { Text(stringResource(R.string.hint_link_input), color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)) },
            shape = RoundedCornerShape(24.dp),
            trailingIcon = {
                IconButton(
                    onClick = { clipboardManager.getText()?.text?.let { viewModel.setUrl(it) } },
                    modifier = Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentPaste, 
                        contentDescription = stringResource(R.string.button_copy_title), // reused for paste desc
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
            singleLine = true,
            label = { Text(stringResource(R.string.label_video_link)) }
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = { viewModel.fetchFormats() },
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            shape = RoundedCornerShape(24.dp),
            enabled = uiState !is VGetUiState.Loading && isValidUrl,
            colors = ButtonDefaults.buttonColors(
                containerColor = buttonColor,
                contentColor = contentColor
            ),
            elevation = ButtonDefaults.buttonElevation(
                defaultElevation = if (isValidUrl) 6.dp else 0.dp
            )
        ) {
            if (uiState is VGetUiState.Loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp), 
                    color = Color.White, 
                    strokeWidth = 2.dp
                )
            } else {
                Text(
                    text = stringResource(R.string.button_download), 
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(40.dp))

        // UI State Handling
        // A "chave" da animação é só a FASE (Idle/Loading/FormatSelection/Downloading/Error),
        // não o conteúdo interno — assim o card não "pula" a cada atualização de %
        val phaseKey = when (uiState) {
            is VGetUiState.Idle -> "idle"
            is VGetUiState.Loading -> "loading"
            is VGetUiState.FormatSelection -> "format"
            is VGetUiState.Downloading -> "downloading"
            is VGetUiState.Error -> "error"
            else -> "idle"
        }

        AnimatedContent(
            targetState = phaseKey,
            label = "state_transition",
            transitionSpec = {
                expandVertically() + fadeIn() togetherWith shrinkVertically() + fadeOut()
            }
        ) { phase ->
            when (phase) {
                "format" -> {
                    val state = uiState as? VGetUiState.FormatSelection
                    if (state != null) {
                        FormatSelectionCard(state, onFormatSelected = { formatId, optimize ->
                            viewModel.startDownload(formatId, optimize, state.duration)
                        })
                    }
                }
                "downloading" -> {
                    val state = uiState as? VGetUiState.Downloading
                    if (state != null) {
                        DownloadProgressCard(state.state, onReset = { viewModel.resetState() })
                    }
                }
                "error" -> {
                    val state = uiState as? VGetUiState.Error
                    if (state != null) {
                        ErrorMessage(state.message)
                    }
                }
            }
        }
        
        Spacer(modifier = Modifier.height(40.dp))
    }
}

@Composable
fun ErrorMessage(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message, 
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun FormatSelectionCard(state: VGetUiState.FormatSelection, onFormatSelected: (String, Boolean) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.thumbnail.isNotEmpty()) {
                    AsyncImage(
                        model = state.thumbnail,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(110.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (state.hashtags.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.hashtags.joinToString("  "),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.status_video_on_the_way),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            state.formats.forEach { format ->
                Button(
                    onClick = { onFormatSelected(format.id, false) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .height(56.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = format.label,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun DownloadProgressCard(state: DownloadState, onReset: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (state) {
                is DownloadState.InProgress -> {
                    // Anima suavemente o progresso e o texto da porcentagem,
                    // evitando que o card "pule" a cada atualização numérica
                    val animatedProgress by animateFloatAsState(
                        targetValue = state.progress.coerceIn(0, 100) / 100f,
                        animationSpec = tween(durationMillis = 600),
                        label = "download_progress"
                    )
                    val displayPercent by animateFloatAsState(
                        targetValue = state.progress.coerceIn(0, 100).toFloat(),
                        animationSpec = tween(durationMillis = 600),
                        label = "download_percent"
                    )

                    CircularProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.size(64.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 6.dp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "${displayPercent.toInt()}%",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (state.status.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = state.status,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                is DownloadState.Finished -> {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = SuccessGreen,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.status_completed),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onReset,
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Text(stringResource(R.string.button_download_another))
                    }
                }
                is DownloadState.Error -> {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onReset,
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Text(stringResource(R.string.button_ok))
                    }
                }
                else -> {}
            }
        }
    }
}
