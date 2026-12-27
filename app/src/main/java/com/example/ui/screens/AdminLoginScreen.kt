package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.components.DalalSubTopBar
import com.example.ui.theme.NileEmerald

@Composable
fun AdminLoginScreen(
    needsFirstRunSetup: Boolean,
    onBack: () -> Unit,
    onSetupAdmin: (email: String, fullName: String, password: String, onDone: (Boolean) -> Unit) -> Unit,
    onLoginAdmin: (email: String, password: String, onDone: (Boolean) -> Unit) -> Unit,
) {
    BackHandler(onBack = onBack)

    var email by remember { mutableStateOf("admin@souqifijeebi.sd") }
    var fullName by remember { mutableStateOf("مدير النظام") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        DalalSubTopBar(
            title = if (needsFirstRunSetup) "إعداد حساب الإدارة (/admin/login)" else "تسجيل دخول الإدارة (/admin/login)",
            subtitle = "وصول محمي بصلاحيات RBAC وسجل تدقيق",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Icon(
                imageVector = Icons.Filled.AdminPanelSettings,
                contentDescription = "لوحة الإدارة",
                tint = NileEmerald,
                modifier = Modifier.size(64.dp),
            )
            Text(
                text = if (needsFirstRunSetup) {
                    "تهيئة كلمة مرور المدير لأول مرة"
                } else {
                    "تسجيل دخول لوحة المراجعة والغرف"
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = NileEmerald.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, NileEmerald.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = NileEmerald)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (needsFirstRunSetup) {
                            "لا توجد كلمات مرور مضمّنة في الكود. عيّن كلمة مرور المدير (8 أحرف على الأقل) لتأمين لوحة المراجعة، وعند الربط بالخادم تُستخدم POST /api/v1/admin/login وJWT / HttpOnly Session."
                        } else {
                            "يتم التحقق من الجلسة بصلاحيات RBAC، وتُسجّل كل محاولات الدخول والخروج وتجديد الجلسة في audit_logs."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (needsFirstRunSetup) {
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("اسم المدير") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_name_input"),
                        )
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("البريد الإلكتروني للإدارة") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_email_input"),
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("كلمة المرور") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPassword) "إخفاء كلمة المرور" else "إظهار كلمة المرور",
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_password_input"),
                    )

                    Button(
                        enabled = !submitting,
                        onClick = {
                            submitting = true
                            if (needsFirstRunSetup) {
                                onSetupAdmin(email, fullName, password) { submitting = false }
                            } else {
                                onLoginAdmin(email, password) { submitting = false }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NileEmerald),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("admin_login_submit_button"),
                    ) {
                        Text(
                            if (needsFirstRunSetup) "حفظ والدخول إلى لوحة الإدارة" else "تسجيل الدخول الآمن",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
