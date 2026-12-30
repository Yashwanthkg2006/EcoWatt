package com.ecowatt.campus

import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import android.app.Activity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val Navy = Color(0xFF102A43)
private val Green = Color(0xFF16A36A)
private val Pale = Color(0xFFF3F7F5)
private val Muted = Color(0xFF718096)
private val Ink = Color(0xFF172B4D)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { EcoWattApp() }
    }
}

data class Area(
    val name: String,
    val subtitle: String,
    val watts: Int,
    val kwh: Double,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val online: Boolean = true
)

@Composable
fun EcoWattApp() {
    var page by remember { mutableStateOf("Dashboard") }
    val auth = remember { FirebaseAuth.getInstance() }
    var userName by remember { mutableStateOf("Campus Admin") }
    var signedIn by remember { mutableStateOf(auth.currentUser != null) }
    var authLoading by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val googleClientId = "177490193215-sjmndfs4nd2lbtojs13h1cacgvfcn7rk.apps.googleusercontent.com"
    val googleSignInClient = remember {
        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(googleClientId)
            .requestEmail()
            .build()
        GoogleSignIn.getClient(context, options)
    }
    val googleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                val account = task.getResult(ApiException::class.java)
                val credential = GoogleAuthProvider.getCredential(account.idToken, null)
                authLoading = true
                auth.signInWithCredential(credential)
                    .addOnCompleteListener { signInTask ->
                        authLoading = false
                        if (signInTask.isSuccessful) {
                            userName = auth.currentUser?.displayName
                                ?: auth.currentUser?.email?.substringBefore("@")
                                        ?: "Campus Admin"
                            signedIn = true
                            authError = null
                        } else {
                            authError = signInTask.exception?.localizedMessage ?: "Google sign-in failed."
                        }
                    }
            } catch (e: ApiException) {
                authError = e.localizedMessage ?: "Google sign-in was cancelled or failed."
            }
        } else {
            authError = "Google sign-in was cancelled."
        }
    }

    LaunchedEffect(Unit) {
        auth.currentUser?.let { user ->
            userName = user.displayName ?: user.email?.substringBefore("@") ?: "Campus Admin"
            signedIn = true
        }
    }
    var showRegister by remember { mutableStateOf(false) }
    var tariff by remember { mutableFloatStateOf(7.5f) }
    var relayOn by remember { mutableStateOf(false) }
    var currentA by remember { mutableStateOf<Double?>(null) }
    var sensorStatus by remember { mutableStateOf("WAITING") }
    var deviceOnline by remember { mutableStateOf(false) }
    var databaseError by remember { mutableStateOf<String?>(null) }
    val deviceRef = remember { FirebaseDatabase.getInstance().getReference("devices/esp32_01") }

    DisposableEffect(deviceRef) {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                currentA = snapshot.child("live").child("currentA").getValue(Double::class.java)
                sensorStatus = snapshot.child("live").child("sensorStatus").getValue(String::class.java) ?: "UNKNOWN"
                deviceOnline = snapshot.child("status").child("online").getValue(Boolean::class.java) ?: false
                // The app switch represents the requested command.
                // Read commands/relay first so an old device status cannot override it.
                val commandState = snapshot.child("commands").child("relay").getValue(String::class.java)
                val confirmedState = snapshot.child("status").child("relayState").getValue(String::class.java)
                relayOn = (commandState ?: confirmedState ?: "OFF").equals("ON", ignoreCase = true)
                databaseError = null
            }

            override fun onCancelled(error: DatabaseError) {
                databaseError = error.message
            }
        }
        deviceRef.addValueEventListener(listener)
        onDispose { deviceRef.removeEventListener(listener) }
    }

    fun sendRelayCommand(turnOn: Boolean) {
        val command = if (turnOn) "ON" else "OFF"
        deviceRef.child("commands").child("relay").setValue(command)
            .addOnSuccessListener { databaseError = null }
            .addOnFailureListener {
                databaseError = it.localizedMessage ?: "Could not send relay command"
            }
    }

    var demoMode by remember { mutableStateOf(true) }
    var alertLimit by remember { mutableFloatStateOf(1500f) }
    var assistantInput by remember { mutableStateOf("") }
    var assistantReply by remember { mutableStateOf("Hello! I’m your EcoWatt energy assistant. Ask me about usage, bills or energy-saving ideas.") }

    val areas = remember {
        listOf(
            Area("Classroom 101", "Main Block · Ground floor", 620, 3.8, Icons.Default.School),
            Area("Computer Lab", "Main Block · First floor", 1180, 7.2, Icons.Default.Computer),
            Area("Library", "Central Block · Second floor", 340, 2.1, Icons.Default.LocalLibrary),
            Area("Physics Lab", "Science Block · First floor", 890, 5.4, Icons.Default.Science)
        )
    }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Green, secondary = Navy, background = Pale,
            surface = Color.White, onPrimary = Color.White, onSurface = Ink
        )
    ) {
        if (!signedIn) {
            AuthScreen(
                register = showRegister,
                onToggle = { showRegister = !showRegister },
                loading = authLoading,
                errorMessage = authError,
                onSubmit = { name, email, password, register ->
                    val cleanEmail = email.trim()
                    if (cleanEmail.isBlank() || password.isBlank()) {
                        authError = "Please enter your email and password."
                    } else if (register && name.isBlank()) {
                        authError = "Please enter your full name."
                    } else if (register && password.length < 6) {
                        authError = "Password must contain at least 6 characters."
                    } else {
                        authLoading = true
                        authError = null
                        val operation = if (register) {
                            auth.createUserWithEmailAndPassword(cleanEmail, password)
                        } else {
                            auth.signInWithEmailAndPassword(cleanEmail, password)
                        }
                        operation.addOnCompleteListener { task ->
                            if (task.isSuccessful) {
                                val user = auth.currentUser
                                if (register && user != null) {
                                    val profile = UserProfileChangeRequest.Builder()
                                        .setDisplayName(name.trim())
                                        .build()
                                    user.updateProfile(profile).addOnCompleteListener {
                                        userName = name.trim()
                                        authLoading = false
                                        signedIn = true
                                    }
                                } else {
                                    userName = user?.displayName
                                        ?: user?.email?.substringBefore("@")
                                                ?: "Campus Admin"
                                    authLoading = false
                                    signedIn = true
                                }
                            } else {
                                authLoading = false
                                authError = task.exception?.localizedMessage ?: "Authentication failed. Please try again."
                            }
                        }
                    }
                },
                onGoogleSignIn = {
                    authError = null
                    googleLauncher.launch(googleSignInClient.signInIntent)
                }
            )
        } else {
            Scaffold(
                containerColor = Pale,
                bottomBar = {
                    NavigationBar(containerColor = Color.White) {
                        val destinations = listOf(
                            "Dashboard" to Icons.Default.Dashboard,
                            "Areas" to Icons.Default.Apartment,
                            "History" to Icons.Default.BarChart,
                            "Alerts" to Icons.Default.Notifications,
                            "Profile" to Icons.Default.Person
                        )
                        destinations.forEach { (label, icon) ->
                            NavigationBarItem(
                                selected = page == label,
                                onClick = { page = label },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, fontSize = 10.sp) }
                            )
                        }
                    }
                }
            ) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    when (page) {
                        "Dashboard" -> DashboardScreen(
                            userName, demoMode, relayOn, areas, tariff,
                            currentA, sensorStatus, deviceOnline, databaseError,
                            onRelay = { sendRelayCommand(!relayOn) },
                            onNavigate = { page = it }
                        )
                        "Areas" -> AreasScreen(areas, onOpen = { page = "Load Control" })
                        "History" -> HistoryScreen(areas)
                        "Alerts" -> AlertsScreen(alertLimit, onLimit = { alertLimit = it })
                        "Profile" -> ProfileScreen(
                            userName, demoMode, tariff,
                            onDemo = { demoMode = it },
                            onTariff = { tariff = it },
                            onAssistant = { page = "AI Assistant" },
                            onLogout = {
                                auth.signOut()
                                googleSignInClient.signOut()
                                signedIn = false
                                userName = "Campus Admin"
                                page = "Dashboard"
                            }
                        )
                        "Billing" -> BillingScreen(areas, tariff, onBack = { page = "Dashboard" })
                        "Load Control" -> LoadControlScreen(relayOn, onRelay = { sendRelayCommand(it) }, onBack = { page = "Areas" })
                        "AI Assistant" -> AssistantScreen(
                            assistantInput, { assistantInput = it }, assistantReply,
                            onAsk = {
                                assistantReply = when {
                                    assistantInput.contains("bill", true) -> "Your estimated bill is based on recorded/demo energy in kWh multiplied by your configured tariff. Current demo estimate: ₹${"%.2f".format(areas.sumOf { it.kwh } * tariff)}."
                                    assistantInput.contains("save", true) -> "Try switching off unused lights and lab equipment, use daylight where possible, and review high-consumption areas during non-working hours."
                                    assistantInput.contains("usage", true) -> "The highest demo load is the Computer Lab at 1,180 W. Check equipment schedules and standby loads."
                                    else -> "Based on the available demo data, monitor high-load areas, compare daily kWh and switch off unused supported loads. Real recommendations require verified sensor history."
                                }
                            },
                            onBack = { page = "Dashboard" }
                        )
                        else -> DashboardScreen(userName, demoMode, relayOn, areas, tariff,
                            currentA, sensorStatus, deviceOnline, databaseError,
                            { sendRelayCommand(!relayOn) }, { page = it })
                    }
                }
            }
        }
    }
}

@Composable
fun AuthScreen(
    register: Boolean,
    onToggle: () -> Unit,
    loading: Boolean,
    errorMessage: String?,
    onSubmit: (String, String, String, Boolean) -> Unit,
    onGoogleSignIn: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize().background(Navy), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth().padding(24.dp)
                .background(Color.White, RoundedCornerShape(28.dp)).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.size(66.dp).background(Green, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.EnergySavingsLeaf, null, tint = Color.White, modifier = Modifier.size(36.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text("EcoWatt", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Navy)
            Text("Smart Campus Energy Management", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(26.dp))
            Text(if (register) "Create your account" else "Welcome back", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(18.dp))
            if (register) {
                OutlinedTextField(name, { name = it }, label = { Text("Full name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            }
            OutlinedTextField(email, { email = it }, label = { Text("Email address") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(password, { password = it }, label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
            if (!errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(errorMessage, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = { onSubmit(name, email, password, register) },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text(if (register) "Create account" else "Sign in")
                }
            }
            OutlinedButton(
                onClick = onGoogleSignIn,
                enabled = !loading,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Continue with Google")
            }
            TextButton(onClick = onToggle, enabled = !loading) {
                Text(if (register) "Already have an account? Sign in" else "New to EcoWatt? Create account")
            }
            Text("SECURE SIGN-IN · FIREBASE", color = Green, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun Header(title: String, subtitle: String? = null, action: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 23.sp, fontWeight = FontWeight.Bold, color = Navy)
            if (subtitle != null) Text(subtitle, color = Muted, fontSize = 12.sp)
        }
        if (action != null) IconButton(onClick = action) { Icon(Icons.Default.ArrowBack, null, tint = Navy) }
    }
}

@Composable
fun DashboardScreen(
    user: String, demo: Boolean, relayOn: Boolean, areas: List<Area>, tariff: Float,
    currentA: Double?, sensorStatus: String, deviceOnline: Boolean, databaseError: String?,
    onRelay: () -> Unit, onNavigate: (String) -> Unit
) {
    val totalW = areas.sumOf { it.watts }
    val totalKwh = areas.sumOf { it.kwh }
    LazyColumn(contentPadding = PaddingValues(bottom = 20.dp)) {
        item {
            Row(Modifier.fillMaxWidth().background(Navy).padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Good evening,", color = Color(0xFFB9C9D6), fontSize = 13.sp)
                    Text(user, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Campus energy overview", color = Color(0xFFB9C9D6), fontSize = 12.sp)
                }
                Icon(Icons.Default.EnergySavingsLeaf, null, tint = Color(0xFF5DE0A0), modifier = Modifier.size(34.dp))
            }
        }
        item {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(color = Color(0xFFFFF2D6), shape = CircleShape) {
                    Text(if (demo) "  DEMO DATA  " else "  LIVE DATA  ", color = Color(0xFF8A5A00), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(6.dp))
                }
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(Green, CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text("Device preview", fontSize = 11.sp, color = Muted)
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp), colors = CardDefaults.cardColors(containerColor = Navy), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Text("TOTAL POWER CONSUMPTION", color = Color(0xFFB9C9D6), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$totalW", color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold)
                        Text(" W", color = Color(0xFFB9C9D6), modifier = Modifier.padding(bottom = 7.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MiniMetric("Energy today", "%.1f kWh".format(totalKwh), Modifier.weight(1f))
                        MiniMetric("Est. bill", "₹%.0f".format(totalKwh * tariff), Modifier.weight(1f))
                    }
                }
            }
        }
        item { SectionTitle("System status") }
        item {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatusCard("ESP32 device", if (deviceOnline) "ONLINE" else "OFFLINE", if (deviceOnline) Icons.Default.Wifi else Icons.Default.WifiOff, Modifier.weight(1f))
                StatusCard("Relay load", if (relayOn) "ON" else "OFF", Icons.Default.Power, Modifier.weight(1f))
            }
        }
        item {
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("LIVE SENSOR DATA", color = Navy, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Current: ${currentA?.let { "%.2f A".format(it) } ?: "No reading yet"}", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Green)
                    Text("Sensor: $sensorStatus", color = Muted, fontSize = 12.sp)
                    if (databaseError != null) Text("Database error: $databaseError", color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                }
            }
        }
        item { SectionTitle("Quick controls") }
        item {
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(18.dp)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Test relay switch", fontWeight = FontWeight.SemiBold)
                        Text("Sends ON/OFF command to Firebase", fontSize = 11.sp, color = Muted)
                        Text(
                            if (relayOn) "Command status: ON" else "Command status: OFF",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (relayOn) Green else Muted
                        )
                    }
                    Switch(checked = relayOn, onCheckedChange = { onRelay() })
                }
            }
        }
        item { SectionTitle("Area overview") }
        items(areas.take(3)) { area -> AreaRow(area) }
        item {
            TextButton(onClick = { onNavigate("Areas") }, modifier = Modifier.fillMaxWidth()) { Text("View all campus areas") }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { onNavigate("Billing") }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.ReceiptLong, null); Spacer(Modifier.width(6.dp)); Text("Billing") }
                OutlinedButton(onClick = { onNavigate("AI Assistant") }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text("AI Assistant") }
            }
        }
    }
}

@Composable
fun MiniMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.background(Color(0xFF1C405D), RoundedCornerShape(14.dp)).padding(12.dp)) {
        Text(label, color = Color(0xFFB9C9D6), fontSize = 10.sp)
        Text(value, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun StatusCard(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp)) {
            Icon(icon, null, tint = Green)
            Spacer(Modifier.height(8.dp))
            Text(title, fontSize = 11.sp, color = Muted)
            Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Navy, modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 10.dp))
}

@Composable
fun AreaRow(area: Area) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(Color(0xFFE5F5EC), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                Icon(area.icon, null, tint = Green)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(area.name, fontWeight = FontWeight.SemiBold)
                Text(area.subtitle, color = Muted, fontSize = 11.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${area.watts} W", fontWeight = FontWeight.Bold, color = Navy)
                Text("%.1f kWh".format(area.kwh), color = Muted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun AreasScreen(areas: List<Area>, onOpen: () -> Unit) {
    Column {
        Header("Campus areas", "Monitor classrooms, labs and library")
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            items(areas) { area ->
                AreaRow(area)
                TextButton(onClick = onOpen, modifier = Modifier.align(Alignment.End).padding(end = 16.dp)) { Text("Open load control") }
            }
        }
    }
}

@Composable
fun HistoryScreen(areas: List<Area>) {
    Column {
        Header("Energy history", "Illustrative demo trends")
        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(18.dp)) {
                Text("Weekly consumption", fontWeight = FontWeight.Bold, color = Navy)
                Text("kWh · Sample data for interface preview", color = Muted, fontSize = 11.sp)
                Spacer(Modifier.height(18.dp))
                SimpleBarChart(listOf(3.2f, 4.1f, 3.7f, 5.2f, 4.8f, 6.1f, 4.4f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("Mon","Tue","Wed","Thu","Fri","Sat","Sun").forEach { Text(it, fontSize = 10.sp, color = Muted) }
                }
            }
        }
        SectionTitle("Area usage")
        areas.forEach { AreaRow(it) }
    }
}

@Composable
fun SimpleBarChart(values: List<Float>) {
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val max = values.maxOrNull() ?: 1f
        val barWidth = size.width / (values.size * 1.8f)
        values.forEachIndexed { i, v ->
            val h = size.height * (v / max) * 0.85f
            val x = i * (size.width / values.size) + barWidth / 2
            drawLine(Green, Offset(x, size.height), Offset(x, size.height - h), barWidth, cap = StrokeCap.Round)
        }
        for (i in 1..3) {
            val y = size.height * i / 4
            drawLine(Color(0xFFE6ECE9), Offset(0f, y), Offset(size.width, y), 1f)
        }
    }
}

@Composable
fun BillingScreen(areas: List<Area>, tariff: Float, onBack: () -> Unit) {
    val kwh = areas.sumOf { it.kwh }
    Column {
        Header("Electricity billing", "Estimated charges · demo data", onBack)
        Card(Modifier.fillMaxWidth().padding(16.dp), colors = CardDefaults.cardColors(containerColor = Navy), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(22.dp)) {
                Text("ESTIMATED TOTAL", color = Color(0xFFB9C9D6), fontSize = 11.sp)
                Text("₹%.2f".format(kwh * tariff), color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text("%.2f kWh × ₹%.2f per unit".format(kwh, tariff), color = Color(0xFFB9C9D6), fontSize = 12.sp)
            }
        }
        SectionTitle("Bill breakdown")
        InfoLine("Total recorded energy", "%.2f kWh".format(kwh))
        InfoLine("Configured tariff", "₹%.2f / kWh".format(tariff))
        InfoLine("Estimated energy charge", "₹%.2f".format(kwh * tariff))
        InfoLine("Other utility charges", "Not included")
        Text("This is an estimate. Actual electricity bills may include fixed charges, taxes and other adjustments.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(20.dp))
    }
}

@Composable
fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Muted, fontSize = 13.sp)
        Text(value, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
    HorizontalDivider(color = Color(0xFFE7ECE9), modifier = Modifier.padding(horizontal = 20.dp))
}

@Composable
fun LoadControlScreen(relayOn: Boolean, onRelay: (Boolean) -> Unit, onBack: () -> Unit) {
    Column {
        Header("Remote load control", "Relay control preview", onBack)
        Card(Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Power, null, tint = if (relayOn) Green else Muted, modifier = Modifier.size(64.dp))
                Text(if (relayOn) "LOAD ON" else "LOAD OFF", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Navy)
                Text(
                    if (relayOn) "Command sent: ON" else "Command sent: OFF",
                    color = if (relayOn) Green else Muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text("Firebase command preview. Physical relay operation requires ESP32 firmware.", color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(18.dp))
                Switch(checked = relayOn, onCheckedChange = onRelay)
            }
        }
        Text("Safety notice", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp))
        Text("Physical relay operation is not enabled in this preview. Mains wiring and load testing must be designed and supervised by a qualified person.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(20.dp))
    }
}

@Composable
fun AlertsScreen(limit: Float, onLimit: (Float) -> Unit) {
    Column {
        Header("Alerts & notifications", "Configure energy monitoring thresholds")
        Card(Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(18.dp)) {
                Text("High consumption threshold", fontWeight = FontWeight.Bold)
                Text("${limit.roundToInt()} W", color = Green, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Slider(value = limit, onValueChange = onLimit, valueRange = 300f..3000f)
                Text("A high-consumption alert can be triggered when verified live readings exceed this value.", color = Muted, fontSize = 11.sp)
            }
        }
        SectionTitle("Recent alert examples")
        AlertRow("High energy usage", "Computer Lab · Sample alert", Icons.Default.Warning)
        AlertRow("Device offline", "ESP32 has not reported recently · Sample", Icons.Default.WifiOff)
        AlertRow("Usage summary", "Daily campus summary · Sample", Icons.Default.Insights)
        Text("These are sample alert entries. Push notifications require Firebase/device integration.", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(20.dp))
    }
}

@Composable
fun AlertRow(title: String, detail: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Color(0xFFDA9A2B))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
fun ProfileScreen(
    user: String, demo: Boolean, tariff: Float, onDemo: (Boolean) -> Unit,
    onTariff: (Float) -> Unit, onAssistant: () -> Unit, onLogout: () -> Unit
) {
    Column {
        Header("Profile & settings", "Account and application preferences")
        Card(Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(18.dp)) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).background(Color(0xFFE5F5EC), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Person, null, tint = Green, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(user, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("Campus administrator · Local preview", color = Muted, fontSize = 11.sp)
                }
            }
        }
        SectionTitle("Application settings")
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Demo / simulation mode", fontWeight = FontWeight.SemiBold)
                Text("Use clearly labelled sample readings", color = Muted, fontSize = 11.sp)
            }
            Switch(demo, onDemo)
        }
        Text("Electricity tariff (₹ / kWh)", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 20.dp))
        Text("₹%.2f".format(tariff), color = Green, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp))
        Slider(value = tariff, onValueChange = onTariff, valueRange = 1f..20f, modifier = Modifier.padding(horizontal = 16.dp))
        ListItem(headlineContent = { Text("AI Energy Assistant") }, leadingContent = { Icon(Icons.Default.AutoAwesome, null) }, modifier = Modifier.clickable { onAssistant() })
        ListItem(headlineContent = { Text("Sign out") }, leadingContent = { Icon(Icons.Default.Logout, null) }, modifier = Modifier.clickable { onLogout() })
        Text("EcoWatt v1.0 · Demo build", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(20.dp))
    }
}

@Composable
fun AssistantScreen(
    input: String, onInput: (String) -> Unit, reply: String, onAsk: () -> Unit, onBack: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Header("AI Energy Assistant", "Rule-based preview assistant", onBack)
        Card(Modifier.fillMaxWidth().weight(1f).padding(16.dp), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, null, tint = Green)
                    Spacer(Modifier.width(8.dp))
                    Text("EcoWatt Assistant", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(16.dp))
                Text(reply, color = Ink, fontSize = 14.sp)
                Spacer(Modifier.weight(1f))
                Text("Try asking: How can we save energy? · Explain my bill · Which area uses most?", color = Muted, fontSize = 11.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(input, onInput, modifier = Modifier.weight(1f), placeholder = { Text("Ask about energy...") }, singleLine = true)
            IconButton(onClick = onAsk) { Icon(Icons.Default.Send, null, tint = Green) }
        }
    }
}