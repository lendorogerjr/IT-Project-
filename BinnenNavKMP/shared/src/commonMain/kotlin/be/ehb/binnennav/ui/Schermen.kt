package be.ehb.binnennav.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.ehb.binnennav.model.Graaf
import be.ehb.binnennav.model.Knoop
import be.ehb.binnennav.model.KnoopSoort
import be.ehb.binnennav.nav.Afslag
import be.ehb.binnennav.nav.NavModel
import be.ehb.binnennav.nav.ScanStatus
import be.ehb.binnennav.nav.Scherm

// Palet uit het Figma-ontwerp (BinnenNav).
internal val Donker = Color(0xFF185446)
internal val Limoen = Color(0xFFDFFA94)
internal val Zacht = Color(0xFFEAF0E9)
internal val Papier = Color(0xFFF7F8F5)
internal val Inkt = Color(0xFF16302A)
internal val Grijs = Color(0xFF5E6B65)
internal val Rand = Color(0xFFDCE3DD)
internal val Oranje = Color(0xFFE8892B)
private val Rood = Color(0xFFD64545)

// Namen die de kaart (Kaart.kt) gebruikt.
internal val Groen = Donker
internal val GroenDonker = Donker
internal val GroenLicht = Zacht

private val kleuren = lightColorScheme(
    primary = Donker,
    onPrimary = Color.White,
    primaryContainer = Limoen,
    onPrimaryContainer = Inkt,
    secondary = Donker,
    background = Papier,
    surface = Color.White,
    onSurface = Inkt,
)

private val Rond = RoundedCornerShape(18.dp)
private val KnopVorm = RoundedCornerShape(14.dp)

@Composable
fun Laadscherm(fout: String?) {
    MaterialTheme(colorScheme = kleuren) {
        Box(Modifier.fillMaxSize().background(Papier).safeDrawingPadding(), contentAlignment = Alignment.Center) {
            if (fout == null) CircularProgressIndicator(color = Donker)
            else Text(fout, color = Rood, modifier = Modifier.padding(24.dp), textAlign = TextAlign.Center)
        }
    }
}

/** Alle schermen. Met AR blijft de camera eronder lopen, zodat de uitlijning geldig blijft. */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun Hoofdscherm(model: NavModel, taal: Taal, camera: @Composable (Modifier) -> Unit, kiesTaal: (Taal) -> Unit) {
    val t = taal.teksten()
    val o = taal.ontwerp()
    var locatieKeuze by remember { mutableStateOf(false) }
    val kop = Kop(o, onTaal = { model.toonTaalKeuze() })

    MaterialTheme(colorScheme = kleuren) {
        Box(Modifier.fillMaxSize().background(if (model.heeftAr) Color.Black else Papier)) {
            if (model.heeftAr) camera(Modifier.fillMaxSize())

            when (val s = model.scherm) {
                Scherm.Taal -> TaalScherm(o, kop, kies = { kiesTaal(it); model.taalGekozen() }, terug = { model.taalGekozen() })
                Scherm.Scannen ->
                    if (model.heeftAr) ScanScherm(model, t, o, taal, onHandmatig = { locatieKeuze = true })
                    else StartlocatieScherm(model, t, o, kop, onAnnuleer = null)
                is Scherm.Bevestigen -> BevestigScherm(model, s.knoop, t, o, kop, onElders = { locatieKeuze = true })
                Scherm.Bestemming -> BestemmingScherm(model, t, o, kop)
                is Scherm.Overzicht -> OverzichtScherm(model, s, t, o, kop)
                Scherm.Navigeren ->
                    if (model.heeftAr) ArNavigatieScherm(model, t, o)
                    else NavigatieScherm(model, t, o, kop)
                is Scherm.VerdiepingWissel -> WisselScherm(model, s, o, kop, onHandmatig = { locatieKeuze = true })
                is Scherm.Aangekomen -> AangekomenScherm(model, s.doel, o, kop)
            }

            if (model.hulpOpen) HulpScherm(model, o, kop, onHandmatig = { locatieKeuze = true })
            if (locatieKeuze) StartlocatieScherm(model, t, o, kop, onAnnuleer = { locatieKeuze = false })

            // Terugknop: eerst wat erbovenop ligt sluiten, dan één scherm terug; op het startscherm sluit de app.
            val kanTerug = locatieKeuze || model.hulpOpen || model.scherm != Scherm.Scannen
            BackHandler(enabled = kanTerug) {
                when {
                    locatieKeuze -> locatieKeuze = false
                    model.scherm == Scherm.Taal -> model.taalGekozen()
                    else -> model.terug()
                }
            }
        }
    }
}

// MARK: - Gedeelde opbouw

/** Wat elk scherm bovenaan toont: logo, talen en kruimelpad. */
private class Kop(val o: Ontwerp, val onTaal: () -> Unit)

private fun Graaf.plek(k: Knoop, o: Ontwerp): String {
    val blok = k.naam.firstOrNull()?.takeIf { it.isLetter() }?.uppercaseChar()
    return (if (blok != null) "${o.gebouw} $blok · " else "") + naam(k.verdieping)
}

/**
 * Een volledig scherm zoals in Figma: kop, inhoud, onderaan één grote knop en een tekstlink.
 * @param scroll false als de inhoud zelf een lijst is (LazyColumn).
 */
@Composable
private fun Pagina(
    kop: Kop,
    kruimel: String,
    onTerug: (() -> Unit)?,
    knop: Pair<String, () -> Unit>? = null,
    knopActief: Boolean = true,
    link: Pair<String, () -> Unit>? = null,
    scroll: Boolean = true,
    inhoud: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Papier).safeDrawingPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("↗", color = Donker, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text("BinnenNav", color = Donker, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(
                "NL · FR · EN", color = Inkt, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White).clickable { kop.onTaal() }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(32.dp)) {
            if (onTerug != null) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack, "Terug", tint = Inkt,
                    modifier = Modifier.size(28.dp).clip(CircleShape).clickable { onTerug() }.padding(2.dp),
                )
                Spacer(Modifier.width(20.dp))
            }
            Text("${kop.o.campus}  /  $kruimel", color = Grijs, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)
        }
        Spacer(Modifier.height(16.dp))
        val vak = Modifier.weight(1f).fillMaxWidth()
        Column(if (scroll) vak.verticalScroll(rememberScrollState()) else vak) { inhoud() }
        Spacer(Modifier.height(12.dp))
        knop?.let { (tekst, actie) -> GroteKnop(tekst, knopActief, actie) }
        link?.let { (tekst, actie) ->
            TextButton(onClick = actie, modifier = Modifier.fillMaxWidth()) {
                Text(tekst, color = Donker, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            }
        } ?: Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Titel(tekst: String, grootte: Int = 32) {
    Text(tekst, color = Inkt, fontSize = grootte.sp, lineHeight = (grootte + 6).sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Uitleg(tekst: String, kleur: Color = Grijs) {
    Text(tekst, color = kleur, fontSize = 16.sp, lineHeight = 22.sp)
}

@Composable
private fun Etiket(tekst: String, kleur: Color = Donker) {
    Text(tekst, color = kleur, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp)
}

@Composable
private fun Vak(kleur: Color, modifier: Modifier = Modifier, inhoud: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(Rond).background(kleur).padding(18.dp), content = inhoud)
}

@Composable
private fun Tussen(hoogte: Dp = 16.dp) = Spacer(Modifier.height(hoogte))

@Composable
private fun GroteKnop(tekst: String, actief: Boolean = true, actie: () -> Unit) {
    Button(
        onClick = actie, enabled = actief, modifier = Modifier.fillMaxWidth().height(58.dp), shape = KnopVorm,
        colors = ButtonDefaults.buttonColors(containerColor = Donker, contentColor = Color.White, disabledContainerColor = Rand, disabledContentColor = Grijs),
    ) {
        Text(tekst, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
    }
}

/** Kaartje van de plattegrond in een zachtgroen kader, zoals in het ontwerp. */
@Composable
private fun KaartVak(model: NavModel, verdieping: Int, route: List<Knoop>, hoogte: Dp, positie: be.ehb.binnennav.model.Vec2? = null) {
    Box(Modifier.fillMaxWidth().height(hoogte).clip(Rond).background(Zacht).padding(8.dp)) {
        PlanKaart(model.graaf, verdieping, route, Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)), positie = positie)
        Text(
            model.graaf.naam(verdieping), color = Grijs, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                .clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.85f)).padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

private fun pijl(afslag: Afslag?) = when (afslag) {
    Afslag.links -> "↰"
    Afslag.rechts -> "↱"
    else -> "↑"
}

// MARK: - 13 · Taal

@Composable
private fun TaalScherm(o: Ontwerp, kop: Kop, kies: (Taal) -> Unit, terug: () -> Unit) {
    Pagina(kop, o.kTaal, onTerug = terug, link = "Terug" to terug) {
        Titel(Taal.entries.first { it.ontwerp() === o }.teksten().kiesTaal)
        Tussen(8.dp)
        Uitleg(o.andereTalen)
        Tussen(20.dp)
        for (taal in Taal.entries) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(Rond).background(Color.White)
                    .clickable { kies(taal) }.padding(horizontal = 18.dp, vertical = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${taal.naam}  →", color = Donker, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Vak(Zacht) {
            Text(o.routeBewaard, color = Inkt, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Tussen(6.dp)
            Uitleg(o.routeBewaardUitleg)
        }
    }
}

// MARK: - Scannen (enkel met AR: camera blijft zichtbaar)

@Composable
private fun ScanScherm(model: NavModel, t: Teksten, o: Ontwerp, taal: Taal, onHandmatig: () -> Unit) {
    val status = when (val s = model.scanStatus) {
        ScanStatus.Zoeken -> if (!model.trackingGoed) t.bewegen else t.zoekQr
        is ScanStatus.Gevonden -> t.qrGevonden(s.naam, s.aantal, s.nodig)
        is ScanStatus.TeVer -> t.qrTeVer(s.naam)
        is ScanStatus.Onbekend -> t.qrOnbekend(s.code)
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Vak(Color.White) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("↗ BinnenNav", color = Donker, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                    taal.vlag, fontSize = 22.sp,
                    modifier = Modifier.clip(CircleShape).background(Zacht).clickable { model.toonTaalKeuze() }.padding(8.dp),
                )
            }
            Tussen(8.dp)
            Titel(t.scanTitel, 26)
            Etiket("${o.campus}  /  ${o.kStart}", Grijs)
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(230.dp).border(4.dp, Limoen, RoundedCornerShape(28.dp)))
        }
        Vak(Limoen) {
            Text(t.scanUitleg, color = Inkt, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Tussen(6.dp)
            Text(status, color = Donker)
        }
        Tussen(10.dp)
        GroteKnop(o.startlocatieInvullen, actie = onHandmatig)
    }
}

// MARK: - 12 · Startlocatie invoeren

@Composable
private fun StartlocatieScherm(model: NavModel, t: Teksten, o: Ontwerp, kop: Kop, onAnnuleer: (() -> Unit)?) {
    var zoek by remember { mutableStateOf("") }
    var gekozen by remember { mutableStateOf<Knoop?>(null) }
    val lijst = remember(zoek) {
        val sleutel = Graaf.normaliseer(zoek)
        model.graaf.qrKnopen.filter { sleutel.isEmpty() || Graaf.normaliseer(it.naam).contains(sleutel) }
    }
    // Precies de code getypt: meteen kiezen.
    val exact = lijst.firstOrNull { zoek.isNotBlank() && Graaf.normaliseer(it.naam) == Graaf.normaliseer(zoek) }
    val k = gekozen ?: exact
    val bevestig = {
        if (k != null) {
            onAnnuleer?.invoke()
            model.kiesStartHandmatig(k)
            model.bevestig()
        }
    }
    Pagina(
        kop, o.kStartlocatie, onTerug = onAnnuleer,
        knop = (if (k != null) o.bevestigStart(k.naam) else o.bevestigStart("…")) to bevestig, knopActief = k != null,
        link = onAnnuleer?.let { o.annuleren to it }, scroll = false,
    ) {
        Titel(o.waarSta)
        Tussen(8.dp)
        Uitleg(o.neemCode)
        Tussen(16.dp)
        if (k == null) {
            ZoekVeld(zoek, "A101") { zoek = it; gekozen = null }
            Tussen(12.dp)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(lijst.take(60), key = { it.id }) { r ->
                    LokaalRij(r.naam, model.graaf.plek(r, o), actief = false) { gekozen = r }
                }
            }
        } else {
            Vak(Color.White, Modifier.clickable { gekozen = null; zoek = "" }) {
                Etiket(o.lokaalcode, Grijs)
                Tussen(6.dp)
                Text(k.naam, color = Inkt, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                Tussen(4.dp)
                Uitleg(model.graaf.plek(k, o))
            }
            Tussen()
            Vak(Limoen) {
                Text(o.staatOpDeur(k.naam), color = Inkt, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Tussen(6.dp)
                Uitleg(o.bevestigAlleen, Inkt)
            }
        }
    }
}

@Composable
private fun ZoekVeld(waarde: String, hint: String, wijzig: (String) -> Unit) {
    OutlinedTextField(
        value = waarde, onValueChange = wijzig, modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(hint, fontSize = 18.sp) }, singleLine = true, shape = KnopVorm,
        textStyle = MaterialTheme.typography.titleLarge.copy(color = Inkt),
        leadingIcon = { Icon(Icons.Default.Search, null, tint = Inkt) },
        trailingIcon = { if (waarde.isNotEmpty()) IconButton(onClick = { wijzig("") }) { Icon(Icons.Default.Close, null) } },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Donker, unfocusedBorderColor = Donker,
            focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
        ),
    )
}

@Composable
private fun LokaalRij(naam: String, onder: String, actief: Boolean, extra: String? = null, kies: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(Rond).background(if (actief) Limoen else Color.White).clickable { kies() }.padding(18.dp)) {
        Text(naam, color = Inkt, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Tussen(4.dp)
        Text(onder, color = if (actief) Inkt else Grijs, fontSize = 16.sp)
        extra?.let { Text(it, color = Inkt, fontSize = 14.sp) }
    }
}

// MARK: - 01 · Start bij …

@Composable
private fun BevestigScherm(model: NavModel, knoop: Knoop, t: Teksten, o: Ontwerp, kop: Kop, onElders: () -> Unit) {
    Pagina(
        kop, o.kStart, onTerug = null,
        knop = "${t.jaIkStaHier}  →" to { model.bevestig() },
        link = o.ergensAnders to onElders,
    ) {
        Titel(o.startTitel)
        Tussen(12.dp)
        Uitleg(o.startUitleg)
        Tussen(20.dp)
        KaartVak(model, knoop.verdieping, listOf(knoop), 170.dp, positie = knoop.positie)
        Tussen()
        Vak(Limoen) {
            Etiket(o.jeStartBij, Inkt)
            Tussen(8.dp)
            Text(knoop.naam, color = Inkt, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Tussen(6.dp)
            Text(model.graaf.plek(knoop, o), color = Donker, fontSize = 16.sp)
        }
    }
}

// MARK: - 02/03 · Bestemming kiezen

@Composable
private fun BestemmingScherm(model: NavModel, t: Teksten, o: Ontwerp, kop: Kop) {
    var zoek by remember { mutableStateOf("") }
    var gekozen by remember { mutableStateOf<Knoop?>(null) }
    val start = model.startKnoop
    val lijst = remember(zoek) { model.graaf.zoekLokalen(zoek).filter { it.id != start?.id } }
    val doel = gekozen?.takeIf { it in lijst } ?: lijst.singleOrNull()
    Pagina(
        kop, if (zoek.isEmpty()) o.kBestemming else o.kZoeken, onTerug = { model.opnieuwScannen() },
        knop = (doel?.let { o.routeNaar(it.naam) } ?: o.routeNaar("…")) + "  →" to { doel?.let { model.kiesBestemming(it) } },
        knopActief = doel != null,
        link = o.hulpNodig to { model.hulpOpen = true },
        scroll = false,
    ) {
        Titel(if (zoek.isEmpty()) t.waarNaartoe else o.kiesLokaal)
        Tussen(8.dp)
        start?.let { Uitleg(o.jeVertrektBij(it.naam, model.graaf.plek(it, o))) }
        Tussen(16.dp)
        ZoekVeld(zoek, t.zoekLokaal.substringBefore(" (")) { zoek = it; gekozen = null }
        Tussen(10.dp)
        Uitleg(if (zoek.isEmpty()) o.zoekVoorbeeld else o.spatiesUitleg)
        Tussen(16.dp)
        Etiket(if (zoek.isEmpty()) o.suggesties else o.gevonden(lijst.size), Grijs)
        Tussen(10.dp)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (lijst.isEmpty()) item { Uitleg(t.geenResultaten) }
            items(lijst.take(80), key = { it.id }) { k ->
                LokaalRij(k.naam, model.graaf.plek(k, o), actief = k == doel) { gekozen = k }
            }
            item {
                Vak(Zacht) {
                    Text(o.weetNietTitel, color = Inkt, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Tussen(6.dp)
                    Uitleg(o.weetNietUitleg)
                }
            }
        }
    }
}

// MARK: - 04/05 · Route-overzicht

@Composable
private fun OverzichtScherm(model: NavModel, s: Scherm.Overzicht, t: Teksten, o: Ontwerp, kop: Kop) {
    val ov = s.overzicht
    val start = model.startKnoop
    Pagina(
        kop, o.kRoute, onTerug = { model.terugNaarBestemming() },
        knop = "${o.startRoute}  →" to { model.startNavigatie() }, knopActief = ov != null,
        link = o.bestemmingWijzigen to { model.terugNaarBestemming() },
    ) {
        Titel(o.routeNaarTitel(s.doel.naam))
        Tussen(10.dp)
        Uitleg("${start?.naam ?: "?"}  →  ${s.doel.naam} · ${model.graaf.plek(s.doel, o)}")
        Tussen(18.dp)
        if (ov == null) {
            Vak(Zacht) { Uitleg(t.geenRoute, Oranje) }
        } else {
            Vak(Limoen) {
                Text(o.lopen(ov.minuten, ov.meter.toInt()), color = Inkt, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                Tussen(6.dp)
                Text(
                    if (ov.verdiepingWissels == 0) o.zelfdeVerdieping else o.via(ov.gebruiktLift, model.graaf.naam(s.doel.verdieping)),
                    color = Inkt, fontSize = 16.sp,
                )
            }
        }
        Tussen(14.dp)
        Vak(Color.White, Modifier.clickable { model.zetZonderTrappen(!s.zonderTrappen) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = s.zonderTrappen, onCheckedChange = { model.zetZonderTrappen(it) },
                    colors = CheckboxDefaults.colors(checkedColor = Donker), modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(o.routeZonderTrappen, color = Inkt, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            Tussen(6.dp)
            Uitleg(if (s.zonderTrappen) o.zonderTrappenAan else o.zonderTrappenUit(ov?.gebruiktTrap == true))
        }
        if (ov != null) {
            // Kaart per verdieping; tabjes enkel als de route over meer verdiepingen loopt.
            val delen = ov.delen.filter { it.knopen.size > 1 || it === ov.delen.first() || it === ov.delen.last() }
            var gekozenVerdieping by remember(ov) { mutableStateOf(delen.first().verdieping) }
            Tussen(14.dp)
            if (delen.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    for (d in delen) {
                        val actief = d.verdieping == gekozenVerdieping
                        Text(
                            "${model.graaf.naam(d.verdieping)} · ${d.meter.toInt()} m",
                            color = if (actief) Color.White else Donker, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                            modifier = Modifier.clip(CircleShape).background(if (actief) Donker else Zacht)
                                .clickable { gekozenVerdieping = d.verdieping }.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
                Tussen(8.dp)
            }
            KaartVak(model, gekozenVerdieping, ov.route, 240.dp)
        }
    }
}

// MARK: - 06/09 · Onderweg (zonder AR: klikprototype)

@Composable
private fun NavigatieScherm(model: NavModel, t: Teksten, o: Ontwerp, kop: Kop) {
    val doel = model.doel ?: return
    val tussen = model.tussenDoel
    val lift = tussen?.soort == KnoopSoort.lift
    val i = model.instructie
    val doelTekst = if (tussen != null) t.naarTrap(lift, model.graaf.naam(model.volgendeVerdieping ?: doel.verdieping)) else doel.naam
    Pagina(
        kop, o.kOnderweg, onTerug = { model.terugNaarBestemming() },
        knop = (if (tussen != null) "${o.ikBenAanEinde}  →" else "${o.ikStaBij(doel.naam)}  ✓") to { model.handmatigAangekomen() },
        link = o.verdwaald to { model.hulpOpen = true },
    ) {
        if (model.stappen > 1) {
            Etiket(o.stap(model.stap, model.stappen))
            Tussen(10.dp)
        }
        Titel(if (tussen != null) o.loopNaar(lift) else o.bijna)
        Tussen(18.dp)
        Vak(Limoen) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(pijl(i?.afslag), color = Inkt, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                Text(
                    if (i == null) "…" else t.instructie(i.afslag, i.meter, doelTekst),
                    color = Inkt, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                )
            }
            Tussen(6.dp)
            Text(t.nogMeter(model.resterend), color = Inkt, fontSize = 16.sp)
        }
        Tussen()
        KaartVak(model, model.startKnoop?.verdieping ?: doel.verdieping, model.route, 220.dp)
        Tussen()
        Text(if (tussen != null) o.kijkVoorJe else o.controleerDeur, color = Inkt, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Tussen(4.dp)
        Uitleg(o.nietLive)
    }
}

// MARK: - Onderweg met AR: camera met pijlen, kaartje meebewegend

@Composable
private fun ArNavigatieScherm(model: NavModel, t: Teksten, o: Ontwerp) {
    val doel = model.doel ?: return
    val tussen = model.tussenDoel
    val doelTekst = if (tussen != null) t.naarTrap(tussen.soort == KnoopSoort.lift, model.graaf.naam(model.volgendeVerdieping ?: doel.verdieping)) else doel.naam
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        val i = model.instructie
        Vak(Limoen) {
            if (model.stappen > 1) { Etiket(o.stap(model.stap, model.stappen), Inkt); Tussen(6.dp) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(pijl(i?.afslag), color = Inkt, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(14.dp))
                Text(if (i == null) "…" else t.instructie(i.afslag, i.meter, doelTekst), color = Inkt, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        // Tracking kwijt (te snel bewogen, witte muur, te donker): pijlen kunnen dan verschuiven.
        if (!model.trackingGoed) {
            Tussen(8.dp)
            Surface(shape = Rond, color = Color.Black.copy(alpha = 0.6f)) { Text(t.bewegen, color = Color.White, modifier = Modifier.padding(14.dp)) }
        }
        if (model.vanRoute) {
            Tussen(8.dp)
            Surface(shape = Rond, color = Oranje, modifier = Modifier.clickable { model.hulpOpen = true }) {
                Text("⚠️  ${t.vanRoute}", color = Color.White, modifier = Modifier.padding(14.dp))
            }
        }
        // Rechtop = camera + meebewegend kaartje; toestel plat of knop 🗺 = grote kaart.
        var kaartOpen by remember { mutableStateOf(false) }
        val groteKaart = kaartOpen || model.toestelPlat
        Tussen(12.dp)
        if (!groteKaart) Spacer(Modifier.weight(1f))
        PlanKaart(
            model.graaf, model.startKnoop?.verdieping ?: doel.verdieping, model.route,
            Modifier.fillMaxWidth().then(if (groteKaart) Modifier.weight(1f) else Modifier.height(170.dp)).clip(Rond).border(1.dp, Rand, Rond),
            positie = model.kaartPositie, richting = model.kaartRichting, volg = !groteKaart,
        )
        Tussen(12.dp)
        Vak(Color.White) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(doel.naam, color = Inkt, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text(t.nogMeter(model.resterend), color = Grijs)
                }
                Surface(shape = CircleShape, color = if (kaartOpen) Donker else Zacht, modifier = Modifier.clickable { kaartOpen = !kaartOpen }) {
                    Text("🗺", fontSize = 20.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                }
                Spacer(Modifier.width(8.dp))
                Surface(shape = CircleShape, color = Zacht, modifier = Modifier.clickable { model.hulpOpen = true }) {
                    Text("?", color = Donker, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { model.terugNaarBestemming() }, colors = ButtonDefaults.buttonColors(containerColor = Rood), shape = KnopVorm) {
                    Text(t.stop)
                }
            }
        }
    }
}

// MARK: - 07/08 · Lift of trap

@Composable
private fun WisselScherm(model: NavModel, s: Scherm.VerdiepingWissel, o: Ontwerp, kop: Kop, onHandmatig: () -> Unit) {
    val lift = s.via.soort == KnoopSoort.lift
    val naar = model.graaf.naam(s.naarVerdieping)
    val inhoud: @Composable ColumnScope.() -> Unit = {
        if (model.stappen > 1) {
            Etiket(o.stap(model.stap, model.stappen))
            Tussen(10.dp)
        }
        Titel(o.neem(lift, naar))
        Tussen(18.dp)
        Column(Modifier.fillMaxWidth().clip(Rond).background(Donker).padding(18.dp)) {
            Etiket("↑  " + if (lift) o.drukOp else o.gaNaar, Limoen)
            Text(s.naarVerdieping.toString(), color = Color.White, fontSize = 88.sp, fontWeight = FontWeight.SemiBold)
            Text(naar, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        Tussen()
        Vak(Zacht) {
            Text(if (lift) o.liftTip(naar) else o.trapTip, color = Inkt, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Tussen(6.dp)
            Uitleg(if (lift) o.liftTipUitleg else o.trapTipUitleg)
        }
        Tussen()
        Uitleg(if (model.heeftAr) o.scanBoven else o.gaPasVerder)
    }
    if (model.heeftAr) {
        // Met AR: camera zichtbaar laten zodat je boven meteen een QR-code kan scannen.
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.Bottom) {
            Vak(Papier) {
                inhoud()
                Tussen(12.dp)
                GroteKnop(o.startlocatieInvullen, actie = onHandmatig)
                TextButton(onClick = { model.hulpOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(o.verdwaald, color = Donker, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    } else {
        Pagina(
            kop, o.kOnderweg, onTerug = { model.terugNaarBestemming() },
            knop = "${o.ikBenOp(naar)}  →" to { model.opVolgendeVerdieping() },
            link = o.verdwaald to { model.hulpOpen = true },
            inhoud = inhoud,
        )
    }
}

// MARK: - 10 · Aangekomen

@Composable
private fun AangekomenScherm(model: NavModel, doel: Knoop, o: Ontwerp, kop: Kop) {
    Pagina(
        kop, o.kAangekomen, onTerug = { model.nieuweBestemming() },
        knop = o.nieuweRoute to { model.nieuweBestemming() },
        link = o.routeOpnieuw to { model.kiesBestemming(doel) },
    ) {
        Column(Modifier.fillMaxWidth().clip(Rond).background(Donker).padding(horizontal = 18.dp, vertical = 24.dp)) {
            Icon(Icons.Default.Check, null, tint = Limoen, modifier = Modifier.size(48.dp))
            Tussen(20.dp)
            Text(
                Taal.entries.first { it.ontwerp() === o }.teksten().aangekomenTitel,
                color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.SemiBold,
            )
            Tussen(8.dp)
            Text(doel.naam, color = Color.White, fontSize = 56.sp, fontWeight = FontWeight.SemiBold)
            Tussen(8.dp)
            Text(model.graaf.plek(doel, o), color = Color.White, fontSize = 16.sp)
        }
        Tussen(20.dp)
        Titel(o.welkom(doel.naam), 26)
        Tussen(8.dp)
        Uitleg(o.afgerond)
        Tussen()
        Vak(Zacht) {
            Text(o.andersTitel, color = Inkt, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Tussen(6.dp)
            Uitleg(o.andersUitleg)
        }
    }
}

// MARK: - 11 · Hulp onderweg

@Composable
private fun HulpScherm(model: NavModel, o: Ontwerp, kop: Kop, onHandmatig: () -> Unit) {
    Pagina(
        kop, o.kHulp, onTerug = { model.hulpOpen = false },
        knop = "${o.startlocatieInvullen}  →" to { model.hulpOpen = false; onHandmatig() },
        link = o.terugVorige to { model.hulpOpen = false },
    ) {
        Titel(o.hulpTitel)
        Tussen(12.dp)
        Uitleg(o.hulpUitleg)
        Tussen(18.dp)
        Vak(Limoen) {
            Text("1   ${o.hulpStap1Titel}", color = Inkt, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Tussen(6.dp)
            Uitleg(o.hulpStap1, Inkt)
        }
        Tussen(14.dp)
        Vak(Color.White) {
            Text("2   ${o.hulpStap2Titel}", color = Inkt, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Tussen(6.dp)
            Uitleg(o.hulpStap2(model.doel?.naam))
        }
        Tussen()
        Uitleg(o.hulpQr)
    }
}
