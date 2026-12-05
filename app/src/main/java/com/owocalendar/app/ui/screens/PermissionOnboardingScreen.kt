package com.owocalendar.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlarmOn
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.owocalendar.app.permissions.SystemHealthStatus
import com.owocalendar.app.ui.theme.AmberGold
import com.owocalendar.app.ui.theme.AmberGoldDim
import com.owocalendar.app.ui.theme.CoralRed
import com.owocalendar.app.ui.theme.DarkBg
import com.owocalendar.app.ui.theme.DarkOutline
import com.owocalendar.app.ui.theme.DarkSurface
import com.owocalendar.app.ui.theme.MintGreen
import com.owocalendar.app.ui.theme.MintGreenDim
import com.owocalendar.app.ui.theme.TextMuted
import com.owocalendar.app.ui.theme.TextPrimary
import com.owocalendar.app.ui.theme.TextSecondary

@Composable
fun PermissionOnboardingScreen(
    health: SystemHealthStatus,
    onRequestNotifications: () -> Unit,
    onRequestExactAlarms: () -> Unit,
    onRequestFullScreenIntent: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit,
    onOpenAppDetails: () -> Unit,
    onContinue: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = DarkBg
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (health.allCriticalGranted) MintGreenDim else AmberGoldDim,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = if (health.allCriticalGranted) MintGreen else AmberGold,
                            modifier = Modifier.padding(11.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "Protection anti-veille",
                            color = TextPrimary,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (health.allCriticalGranted) {
                                "Toutes les autorisations critiques sont actives"
                            } else {
                                "${health.missingCriticalCount} réglage(s) requis pour ne jamais rater un shift"
                            },
                            color = if (health.allCriticalGranted) MintGreen else AmberGold,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Android et Samsung One UI mettent les apps en veille la nuit. Active ces 4 réglages pour garantir que ton réveil (45 min avant) et tes rappels (10h15 et 22 min avant) se déclenchent à l'heure exacte.",
                    color = TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }

            item {
                val notifOk = health.postNotificationsGranted &&
                    health.notificationsEnabledGlobally &&
                    health.alarmChannelEnabled
                PermissionStepCard(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "1. Notifications",
                    description = "Nécessaire pour les rappels « Aller dormir » (10h15 avant), « Partir au travail » (22 min avant) et l'affichage de l'alarme.",
                    isGranted = notifOk,
                    actionLabel = "Autoriser",
                    onAction = onRequestNotifications
                )
            }

            item {
                PermissionStepCard(
                    icon = Icons.Rounded.AlarmOn,
                    title = "2. Alarmes et rappels exacts",
                    description = "Permet d'utiliser l'horloge système (AlarmClock) qui réveille le téléphone depuis la veille profonde (Doze) à la seconde près.",
                    isGranted = health.exactAlarmsGranted,
                    actionLabel = "Activer",
                    onAction = onRequestExactAlarms
                )
            }

            item {
                PermissionStepCard(
                    icon = Icons.Rounded.Fullscreen,
                    title = "3. Alarme plein écran (écran verrouillé)",
                    description = "Obligatoire sur Android 14/15 (Samsung S22 Ultra) pour allumer l'écran verrouillé et afficher le réveil dès 5h15.",
                    isGranted = health.fullScreenIntentGranted,
                    actionLabel = "Autoriser",
                    onAction = onRequestFullScreenIntent
                )
            }

            item {
                PermissionStepCard(
                    icon = Icons.Rounded.BatteryChargingFull,
                    title = "4. Batterie non restreinte",
                    description = "Empêche Android de fermer OwOCalendar en arrière-plan ou de bloquer la synchro automatique Skello.",
                    isGranted = health.batteryOptimizationIgnored,
                    actionLabel = "Désactiver l'optimisation",
                    onAction = onRequestBatteryUnrestricted
                )
            }

            // Dedicated Samsung One UI guidance card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurface),
                    border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                tint = AmberGold,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (health.isSamsungDevice) {
                                    "Conseil Samsung One UI détecté"
                                } else {
                                    "Vérification Samsung One UI"
                                },
                                color = AmberGold,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Pour une fiabilité maximale sur S22 Ultra :\n" +
                                "• Infos appli → Batterie → choisis « Non restreinte ».\n" +
                                "• Paramètres → Batterie → Limites d'utilisation en arrière-plan → Applis jamais en veille → ajoute OwOCalendar.",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onOpenAppDetails,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberGold)
                        ) {
                            Text("Ouvrir Infos appli (Batterie)", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onContinue,
                    enabled = health.allCriticalGranted,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberGold,
                        contentColor = Color(0xFF1A1204),
                        disabledContainerColor = DarkOutline,
                        disabledContentColor = TextMuted
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text(
                        text = if (health.allCriticalGranted) {
                            "Tout est prêt — Ouvrir mon planning"
                        } else {
                            "Active les 4 réglages ci-dessus"
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (!health.allCriticalGranted) {
                    TextButton(
                        onClick = onContinue,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    ) {
                        Text(
                            text = "Accéder au planning quand même (non recommandé)",
                            color = TextMuted,
                            fontSize = 13.sp
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun PermissionStepCard(
    icon: ImageVector,
    title: String,
    description: String,
    isGranted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isGranted) MintGreen.copy(alpha = 0.4f) else DarkOutline
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isGranted) MintGreen else AmberGold,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = title,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Icon(
                    imageVector = if (isGranted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = if (isGranted) MintGreen else CoralRed,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = description,
                color = TextMuted,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )

            if (!isGranted) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberGold,
                        contentColor = Color(0xFF1A1204)
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Text(actionLabel, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}
