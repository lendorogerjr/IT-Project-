package be.ehb.binnennav.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.ehb.binnennav.model.Knoop
import be.ehb.binnennav.model.KnoopSoort
import be.ehb.binnennav.nav.Afslag
import be.ehb.binnennav.nav.NavModel
import be.ehb.binnennav.nav.ScanStatus
import be.ehb.binnennav.nav.Scherm

// Groen palet uit het ontwerp.
internal val Groen = Color(0xFF1E8E5A)
internal val GroenDonker = Color(0xFF136B43)
internal val GroenLicht = Color(0xFFE6F4EC)
private val Achtergrond = Color(0xFFF6F8F7)
internal val Oranje = Color(0xFFE8892B)

private val kleuren = lightColorScheme(
    primary = Groen,
    onPrimary = Color.White,
    primaryContainer = GroenLicht,
    onPrimaryContainer = GroenDonker,
    secondary = GroenDonker,
    background = Achtergrond,
    surface = Color.White,
)

private val Rond = RoundedCornerShape(20.dp)

@Composable
fun Laadscherm(fout: String?) {
    MaterialTheme(colorScheme = kleuren) {
        Box(Modifier.fillMaxSize().background(Achtergrond).safeDrawingPadding(), contentAlignment = Alignment.Center) {
            if (fout == null) CircularProgressIndicator()
            else Text(fout, color = Color.Red, modifier = Modifier.padding(24.dp), textAlign = TextAlign.Center)
        }
    }
}

/** Alle schermen boven op het camerabeeld. De AR-sessie blijft lopen, zodat de uitlijning geldig blijft. */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun Hoofdscherm(model: NavModel, taal: Taal, camera: @Composable (Modifier) -> Unit, kiesTaal: (Taal) -> Unit) {
    val t = taal.teksten()
    var locatieKeuze by remember { mutableStateOf(false) }

    MaterialTheme(colorScheme = kleuren) {
        Box(Modifier.fillMaxSize().background(if (model.heeftAr) Color.Black else GroenDonker)) {
            if (model.heeftAr) camera(Modifier.fillMaxSize())

            when (val s = model.scherm) {
                Scherm.Taal -> TaalScherm(taal) { kiesTaal(it); model.taalGekozen() }
                Scherm.Scannen -> ScanScherm(model, t, taal, onTaal = { model.toonTaalKeuze() }, onHandmatig = { locatieKeuze = true })
                is Scherm.Bevestigen -> BevestigScherm(model, s.knoop, t)
                Scherm.Bestemming -> BestemmingScherm(model, t)
                is Scherm.Overzicht -> OverzichtScherm(model, s, t)
                Scherm.Navigeren -> NavigatieScherm(model, t)
                is Scherm.VerdiepingWissel -> WisselScherm(model, s, t, onHandmatig = { locatieKeuze = true })
                is Scherm.Aangekomen -> AangekomenScherm(model, s.doel, t)
            }

            // Terugknop: eerst de locatielijst sluiten, dan één scherm terug; op het startscherm sluit de app.
            val kanTerug = locatieKeuze || model.hulpOpen || (model.scherm != Scherm.Scannen && model.scherm != Scherm.Taal)
            BackHandler(enabled = kanTerug) { if (locatieKeuze) locatieKeuze = false else model.terug() }

            if (model.hulpOpen) HulpScherm(model, t, onHandmatig = { locatieKeuze = true })
            if (locatieKeuze) LocatieKeuze(model, t, onKies = { locatieKeuze = false; model.kiesStartHandmatig(it) }, onSluit = { locatieKeuze = false })
        }
    }
}

// MARK: - Taal

@Composable
private fun TaalScherm(huidig: Taal, kies: (Taal) -> Unit) {
    var gekozen by remember { mutableStateOf(huidig) }
    val tt = gekozen.teksten()
    Column(Modifier.fillMaxSize().background(Achtergrond).safeDrawingPadding().padding(24.dp)) {
        Spacer(Modifier.height(40.dp))
        Text("🌐", fontSize = 48.sp)
        Spacer(Modifier.height(16.dp))
        Text(tt.kiesTaal, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(tt.kiesTaalUitleg, color = Color.Gray)
        Spacer(Modifier.height(24.dp))
        for (taal in Taal.entries) {
            val actief = taal == gekozen
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(Rond)
                    .background(if (actief) GroenLicht else Color.White)
                    .border(2.dp, if (actief) Groen else Color(0xFFE2E6E4), Rond)
                    .clickable { gekozen = taal }.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(taal.vlag, fontSize = 28.sp)
                Spacer(Modifier.width(16.dp))
                Text(taal.naam, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (actief) Icon(Icons.Default.Check, null, tint = Groen)
            }
        }
        Spacer(Modifier.weight(1f))
        GroteKnop(tt.verder) { kies(gekozen) }
    }
}

// MARK: - Scannen

@Composable
private fun ScanScherm(model: NavModel, t: Teksten, taal: Taal, onTaal: () -> Unit, onHandmatig: () -> Unit) {
    val status = when (val s = model.scanStatus) {
        ScanStatus.Zoeken -> if (model.heeftAr && !model.trackingGoed) t.bewegen else t.zoekQr
        is ScanStatus.Gevonden -> t.qrGevonden(s.naam, s.aantal, s.nodig)
        is ScanStatus.TeVer -> t.qrTeVer(s.naam)
        is ScanStatus.Onbekend -> t.qrOnbekend(s.code)
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Kaart(Modifier.weight(1f)) {
                Text(t.scanTitel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(model.graaf.gebouwNaam, color = Color.Gray)
            }
            Spacer(Modifier.width(8.dp))
            Surface(shape = CircleShape, color = Color.White, shadowElevation = 4.dp, modifier = Modifier.clickable { onTaal() }) {
                Text(taal.vlag, fontSize = 24.sp, modifier = Modifier.padding(12.dp))
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            // Zoeker: een vierkant kader waar de QR-code in moet.
            Box(Modifier.size(230.dp).border(4.dp, Color.White, RoundedCornerShape(28.dp)))
            if (!model.heeftAr) Text("QR", color = Color.White.copy(alpha = 0.5f), fontSize = 64.sp, fontWeight = FontWeight.Bold)
        }
        Kaart {
            Text(t.scanUitleg, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(8.dp))
            Text(status, color = GroenDonker, fontWeight = FontWeight.SemiBold)
            if (!model.heeftAr) {
                Spacer(Modifier.height(8.dp))
                Text(t.geenAr, color = Oranje, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onHandmatig) { Text(t.geenQr) }
        }
    }
}

@Composable
private fun BevestigScherm(model: NavModel, knoop: Knoop, t: Teksten) {
    OnderKaart {
        // Kaartje van de plek, zodat je kan nakijken of je echt aan die deur staat.
        PlanKaart(model.graaf, knoop.verdieping, listOf(knoop), Modifier.fillMaxWidth().height(180.dp).clip(Rond), positie = knoop.positie)
        Spacer(Modifier.height(12.dp))
        Text(t.bevestigTitel, color = Color.Gray)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(GroenLicht), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.LocationOn, null, tint = Groen)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(t.staJeBij(knoop.naam), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(model.graaf.naam(knoop.verdieping), color = Color.Gray)
            }
        }
        Spacer(Modifier.height(20.dp))
        GroteKnop(t.jaIkStaHier) { model.bevestig() }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { model.opnieuwScannen() }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = Rond) {
            Text(t.neeOpnieuw)
        }
    }
}

// MARK: - Bestemming

@Composable
private fun BestemmingScherm(model: NavModel, t: Teksten) {
    var zoek by remember { mutableStateOf("") }
    val lijst = remember(zoek) { model.graaf.zoekLokalen(zoek) }
    VolScherm {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { model.opnieuwScannen() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t.terug) }
            Column {
                Text(t.waarNaartoe, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                model.startKnoop?.let { Text(t.jeStaatBij(it.naam), color = Groen) }
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = zoek, onValueChange = { zoek = it }, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(t.zoekLokaal) }, singleLine = true, shape = Rond,
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = { if (zoek.isNotEmpty()) IconButton(onClick = { zoek = "" }) { Icon(Icons.Default.Close, null) } },
        )
        Spacer(Modifier.height(8.dp))
        KnoopLijst(model, lijst.filter { it.id != model.startKnoop?.id }, t) { model.kiesBestemming(it) }
    }
}

@Composable
private fun KnoopLijst(model: NavModel, lijst: List<Knoop>, t: Teksten, kies: (Knoop) -> Unit) {
    if (lijst.isEmpty()) {
        Text(t.geenResultaten, color = Color.Gray, modifier = Modifier.padding(16.dp))
        return
    }
    LazyColumn {
        items(lijst, key = { it.id }) { k ->
            Row(
                Modifier.fillMaxWidth().clickable { kies(k) }.padding(vertical = 14.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(GroenLicht), contentAlignment = Alignment.Center) {
                    Text(k.naam.take(1), color = GroenDonker, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(k.naam, style = MaterialTheme.typography.titleMedium)
                    Text(model.graaf.naam(k.verdieping), color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                }
            }
            HorizontalDivider(color = Color(0xFFEDEFEE))
        }
    }
}

// MARK: - Route-overzicht

@Composable
private fun OverzichtScherm(model: NavModel, s: Scherm.Overzicht, t: Teksten) {
    VolScherm {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { model.terugNaarBestemming() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t.terug) }
            Text(t.routeTitel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Kaart(kleur = GroenLicht) {
            Text("${model.startKnoop?.naam ?: "?"}  →  ${s.doel.naam}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = GroenDonker)
            Text(model.graaf.naam(s.doel.verdieping), color = GroenDonker)
        }
        Spacer(Modifier.height(12.dp))
        val o = s.overzicht
        if (o == null) {
            Kaart { Text(t.geenRoute, color = Oranje) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tegel(t.afstand, "${o.meter.toInt()} m", Modifier.weight(1f))
                Tegel(t.tijd, if (o.minuten == 0) t.minderDanMinuut else t.minuten(o.minuten), Modifier.weight(1f))
                if (o.verdiepingWissels > 0) Tegel(if (o.gebruiktLift) "🛗" else "🪜", t.verdiepingen(o.verdiepingWissels), Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(12.dp))
        Kaart {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.zonderTrappen, style = MaterialTheme.typography.titleMedium)
                    Text(t.zonderTrappenUitleg, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = s.zonderTrappen, onCheckedChange = { model.zetZonderTrappen(it) })
            }
        }
        if (o != null) {
            // Kaart per verdieping; de tabjes tonen ook de afstand op die verdieping (trappenhuizen zonder looproute niet).
            val delen = o.delen.filter { it.knopen.size > 1 || it === o.delen.first() || it === o.delen.last() }
            var gekozen by remember(o) { mutableStateOf(delen.first().verdieping) }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                for (d in delen) {
                    val actief = d.verdieping == gekozen
                    Text(
                        "${model.graaf.naam(d.verdieping)} · ${d.meter.toInt()} m",
                        color = if (actief) Color.White else GroenDonker,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(CircleShape).background(if (actief) Groen else GroenLicht)
                            .clickable { gekozen = d.verdieping }.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            PlanKaart(model.graaf, gekozen, o.route, Modifier.fillMaxWidth().weight(1f).clip(Rond).border(1.dp, Color(0xFFE2E6E4), Rond))
            Spacer(Modifier.height(12.dp))
            GroteKnop(t.start) { model.startNavigatie() }
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Tegel(titel: String, waarde: String, modifier: Modifier) {
    Column(modifier.clip(Rond).background(Color.White).border(1.dp, Color(0xFFE2E6E4), Rond).padding(14.dp)) {
        Text(titel, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
        // Eén regel; lange waarden ("2 verdiepingen") krimpen in plaats van af te breken.
        BasicText(waarde, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.titleMedium.fontSize))
    }
}

// MARK: - Navigeren

@Composable
private fun NavigatieScherm(model: NavModel, t: Teksten) {
    val doel = model.doel ?: return
    val tussen = model.tussenDoel
    val doelTekst = if (tussen != null) t.naarTrap(tussen.soort == KnoopSoort.lift, model.graaf.naam(model.volgendeVerdieping ?: doel.verdieping)) else doel.naam
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        val i = model.instructie
        Row(
            Modifier.fillMaxWidth().clip(Rond).background(Groen).padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when (i?.afslag) { Afslag.links -> "↰"; Afslag.rechts -> "↱"; else -> "↑" },
                color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(16.dp))
            Text(
                if (i == null) "…" else t.instructie(i.afslag, i.meter, doelTekst),
                color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
            )
        }
        // Tracking kwijt (te snel bewogen, witte muur, te donker): pijlen kunnen dan verschuiven.
        if (model.heeftAr && !model.trackingGoed) {
            Spacer(Modifier.height(8.dp))
            Surface(shape = Rond, color = Color.Black.copy(alpha = 0.6f)) {
                Text(t.bewegen, color = Color.White, modifier = Modifier.padding(14.dp))
            }
        }
        if (model.vanRoute) {
            Spacer(Modifier.height(8.dp))
            Surface(shape = Rond, color = Oranje, modifier = Modifier.clickable { model.hulpOpen = true }) {
                Text("⚠️  ${t.vanRoute}", color = Color.White, modifier = Modifier.padding(14.dp))
            }
        }
        // AR + plan samen: rechtop = camera met pijlen en een meebewegend kaartje;
        // toestel plat (of knop 🗺, of geen AR) = grote kaart. Je positie op de kaart komt uit de AR-tracking.
        var kaartOpen by remember { mutableStateOf(false) }
        val grooteKaart = !model.heeftAr || kaartOpen || model.toestelPlat
        val verdieping = model.startKnoop?.verdieping ?: doel.verdieping
        Spacer(Modifier.height(12.dp))
        if (!grooteKaart) Spacer(Modifier.weight(1f))
        PlanKaart(
            model.graaf, verdieping, model.route,
            Modifier.fillMaxWidth().then(if (grooteKaart) Modifier.weight(1f) else Modifier.height(170.dp))
                .clip(Rond).border(1.dp, Color(0xFFE2E6E4), Rond),
            positie = model.kaartPositie, richting = model.kaartRichting, volg = !grooteKaart,
        )
        Spacer(Modifier.height(12.dp))
        Kaart {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(doel.naam, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(t.nogMeter(model.resterend), color = Color.Gray)
                }
                if (model.heeftAr) {
                    Surface(shape = CircleShape, color = if (kaartOpen) Groen else GroenLicht, modifier = Modifier.clickable { kaartOpen = !kaartOpen }) {
                        Text("🗺", fontSize = 20.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Surface(shape = CircleShape, color = GroenLicht, modifier = Modifier.clickable { model.hulpOpen = true }) {
                    Text("?", color = GroenDonker, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { model.terugNaarBestemming() }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD64545)), shape = Rond) {
                    Text(t.stop)
                }
            }
            if (!model.heeftAr) {
                Spacer(Modifier.height(8.dp))
                GroteKnop(t.ikBenEr) { model.handmatigAangekomen() }
            }
        }
    }
}

@Composable
private fun WisselScherm(model: NavModel, s: Scherm.VerdiepingWissel, t: Teksten, onHandmatig: () -> Unit) {
    val lift = s.via.soort == KnoopSoort.lift
    OnderKaart {
        Text(if (lift) "🛗" else "🪜", fontSize = 44.sp)
        Text(t.wisselTitel(lift, model.graaf.naam(s.naarVerdieping)), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(t.wisselUitleg, color = Color.Gray)
        Spacer(Modifier.height(16.dp))
        if (!model.heeftAr) {
            GroteKnop(t.ikBenBoven) { model.opVolgendeVerdieping() }
        } else {
            TextButton(onClick = onHandmatig) { Text(t.geenQr) }
        }
        TextButton(onClick = { model.terugNaarBestemming() }) { Text(t.stop, color = Color(0xFFD64545)) }
    }
}

// MARK: - Aangekomen en hulp

@Composable
private fun AangekomenScherm(model: NavModel, doel: Knoop, t: Teksten) {
    Column(
        Modifier.fillMaxSize().background(Groen).safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(120.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Check, null, tint = Groen, modifier = Modifier.size(72.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text(t.aangekomenTitel, color = Color.White, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text(t.aangekomenBij(doel.naam), color = Color.White, fontSize = 56.sp, fontWeight = FontWeight.Black)
        Text(model.graaf.naam(doel.verdieping), color = Color.White.copy(alpha = 0.8f))
        Spacer(Modifier.weight(1f))
        Button(
            onClick = { model.nieuweBestemming() }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = Rond,
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = GroenDonker),
        ) { Text(t.nieuweBestemming, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun HulpScherm(model: NavModel, t: Teksten, onHandmatig: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickable { model.hulpOpen = false }) {
        OnderKaart {
            Text("🧭", fontSize = 44.sp)
            Text(t.hulpTitel, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(t.hulpUitleg, color = Color.Gray)
            Spacer(Modifier.height(16.dp))
            // Tijdens het navigeren herijkt elke QR-code automatisch: sluiten en scannen volstaat.
            GroteKnop(t.opnieuwScannenKnop) { model.hulpOpen = false }
            TextButton(onClick = { model.hulpOpen = false; onHandmatig() }) { Text(t.geenQr) }
            TextButton(onClick = { model.hulpOpen = false }) { Text(t.sluiten) }
        }
    }
}

@Composable
private fun LocatieKeuze(model: NavModel, t: Teksten, onKies: (Knoop) -> Unit, onSluit: () -> Unit) {
    var zoek by remember { mutableStateOf("") }
    val lijst = remember(zoek) {
        val sleutel = be.ehb.binnennav.model.Graaf.normaliseer(zoek)
        model.graaf.qrKnopen.filter { sleutel.isEmpty() || be.ehb.binnennav.model.Graaf.normaliseer(it.naam).contains(sleutel) }
    }
    VolScherm {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onSluit) { Icon(Icons.Default.Close, t.sluiten) }
            Text(t.kiesLocatie, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Text(t.kiesLocatieUitleg, color = Color.Gray, modifier = Modifier.padding(horizontal = 12.dp))
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = zoek, onValueChange = { zoek = it }, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(t.zoekLokaal) }, singleLine = true, shape = Rond,
            leadingIcon = { Icon(Icons.Default.Search, null) },
        )
        KnoopLijst(model, lijst, t, onKies)
    }
}

// MARK: - Bouwstenen

@Composable
private fun Kaart(modifier: Modifier = Modifier, kleur: Color = Color.White, inhoud: @Composable () -> Unit) {
    Card(modifier.fillMaxWidth(), shape = Rond, colors = CardDefaults.cardColors(containerColor = kleur),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)) {
        Column(Modifier.padding(18.dp)) { inhoud() }
    }
}

/** Kaart onderaan het scherm, boven het camerabeeld. */
@Composable
private fun OnderKaart(inhoud: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), contentAlignment = Alignment.BottomCenter) {
        Kaart(Modifier.clickable(enabled = false) {}) { inhoud() }
    }
}

/** Ondoorzichtig scherm (lijsten, overzicht). */
@Composable
private fun VolScherm(inhoud: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Achtergrond).safeDrawingPadding().padding(16.dp)) { inhoud() }
}

@Composable
private fun GroteKnop(tekst: String, actie: () -> Unit) {
    Button(onClick = actie, modifier = Modifier.fillMaxWidth().height(56.dp), shape = Rond) {
        Text(tekst, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}
