package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ExecutionBackend
import com.example.model.JobStatus
import com.example.model.QueueJob
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StudioColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QueueSheet(
    jobs: List<QueueJob>,
    backend: ExecutionBackend,
    onDismiss: () -> Unit,
    onCancelJob: (String) -> Unit,
    onClearCompleted: () -> Unit,
    onSyncComfyQueue: () -> Unit,
    onInterruptComfy: () -> Unit
) {
    val activeCount = jobs.count { it.status == JobStatus.RUNNING || it.status == JobStatus.PENDING }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Execution Queue", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "$activeCount active · ${jobs.size} total jobs",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close queue")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (backend == ExecutionBackend.COMFYUI) {
                    OutlinedButton(onClick = onSyncComfyQueue, shape = RoundedCornerShape(8.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text(" Sync Remote")
                    }
                    OutlinedButton(
                        onClick = onInterruptComfy,
                        border = BorderStroke(1.dp, StudioColors.Rose),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = null, tint = StudioColors.Rose, modifier = Modifier.size(15.dp))
                        Text(" Interrupt", color = StudioColors.Rose)
                    }
                }
                OutlinedButton(onClick = onClearCompleted, shape = RoundedCornerShape(8.dp)) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(15.dp))
                    Text(" Clear Done")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            if (jobs.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
                    Text(
                        "No jobs queued yet. Generate an image or video in Studio to track execution progress here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    jobs.forEach { job ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        when (job.status) {
                                            JobStatus.RUNNING -> CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            JobStatus.PENDING -> Icon(Icons.Default.Schedule, contentDescription = null, tint = StudioColors.Amber, modifier = Modifier.size(16.dp))
                                            JobStatus.COMPLETED -> Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StudioColors.Emerald, modifier = Modifier.size(16.dp))
                                            JobStatus.FAILED, JobStatus.CANCELLED -> Icon(Icons.Default.Error, contentDescription = null, tint = StudioColors.Rose, modifier = Modifier.size(16.dp))
                                        }
                                        Column {
                                            Text(job.workflowName, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = buildString {
                                                    append(job.mode.wire.uppercase())
                                                    append(" · ")
                                                    append(if (job.backend == ExecutionBackend.COMFYUI) "ComfyUI" else "Local Dream")
                                                    if (job.elapsedMs != null) {
                                                        append(String.format(Locale.US, " · %.1fs", job.elapsedMs / 1000.0))
                                                    }
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    if (job.status == JobStatus.RUNNING || job.status == JobStatus.PENDING) {
                                        TextButton(onClick = { onCancelJob(job.id) }) {
                                            Text("Cancel", color = StudioColors.Rose)
                                        }
                                    }
                                }

                                if (job.positivePrompt.isNotBlank()) {
                                    Text(
                                        text = job.positivePrompt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (job.status == JobStatus.RUNNING || job.status == JobStatus.PENDING) {
                                    LinearProgressIndicator(
                                        progress = { (job.progress / 100f).coerceIn(0.04f, 1f) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (job.currentStep != null && job.totalSteps != null) {
                                                "Step ${job.currentStep} / ${job.totalSteps}"
                                            } else if (job.status == JobStatus.RUNNING) {
                                                "Executing"
                                            } else {
                                                "Waiting in queue"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "${job.progress}%",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (!job.error.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = StudioColors.Rose.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, StudioColors.Rose.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = job.error,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = StudioColors.Rose,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
