package be.ehb.binnennav.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import be.ehb.binnennav.nav.Draai
import be.ehb.binnennav.nav.Betrouwbaarheid
import kotlinx.coroutines.delay
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.ehb.binnennav.model.RouteOverzicht
import be.ehb.binnennav.model.Gebruiker
import be.ehb.binnennav.model.Graaf
import be.ehb.binnennav.model.Knoop
import be.ehb.binnennav.model.KnoopSoort
import be.ehb.binnennav.nav.Afslag
import be.ehb.binnennav.nav.Instructie
import be.ehb.binnennav.nav.NavModel
import be.ehb.binnennav.nav.ScanStatus
import be.ehb.binnennav.nav.Scherm

private val Rond = RoundedCornerShape(18.dp)
private val KnopVorm = RoundedCornerShape(14.dp)

@Composable
fun Laadscherm(fout: String?) {
    MaterialTheme(colorScheme = kleurenSchema(LocalPalet.current)) {
        Box(Modifier.fillMaxSize().background(Papier).safeDrawingPadding(), contentAlignment = Alignment.Center) {
            if (fout == null) CircularProgressIndicator(color = Donker)
            else Text(fout, color = Rood, modifier = Modifier.padding(24.dp), textAlign = TextAlign.Center)
        }
    }
}

/** Alle schermen. Met AR blijft de camera eronder lopen, zodat de uitlijning geldig blijft. */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun Hoofdscherm(
    model: NavModel, taal: Taal, weergave: Weergave, camera: @Composable (Modifier) -> Unit,
    kiesTaal: (Taal) -> Unit, kiesWeergave: (Weergave) -> Unit,
) {
    val t = taal.teksten()
    val o = taal.ontwerp()
    var locatieKeuze by remember { mutableStateOf(false) }
    val kop = Kop(o, t.voorkeurenTitel, onTaal = { model.toonTaalKiezen() }, onInstellingen = { model.toonTaalKeuze() })

    MaterialTheme(colorScheme = kleurenSchema(LocalPalet.current)) {
        Box(Modifier.fillMaxSize().background(if (model.heeftAr) Color.Black else Papier)) {
            if (model.heeftAr) camera(Modifier.fillMaxSize())

            when (val s = model.scherm) {
                // Scherm.Taal = welkom-/voorkeurenscherm (taal, docent/student, rolstoel, weergave).
                Scherm.Taal -> VoorkeurenScherm(model, taal, weergave, o, kop, kiesTaal, kiesWeergave)
                Scherm.TaalKiezen -> TaalScherm(model, taal, o, kop, kiesTaal)
                Scherm.Profiel -> ProfielScherm(model, t, o, kop)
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
            val eersteTaal = model.scherm == Scherm.TaalKiezen && model.eersteStart
            val kanTerug = locatieKeuze || model.hulpOpen || (model.scherm != Scherm.Scannen && !eersteTaal)
            BackHandler(enabled = kanTerug) {
                when {
                    locatieKeuze -> locatieKeuze = false
                    model.scherm == Scherm.Taal || model.scherm == Scherm.TaalKiezen -> model.taalGekozen()
                    model.scherm == Scherm.Profiel -> model.toonTaalKiezen()
                    else -> model.terug()
                }
            }
        }
    }
}

// MARK: - Gedeelde opbouw

/** Wat elk scherm bovenaan toont: logo, talen en kruimelpad. */
private class Kop(val o: Ontwerp, val instellingen: String, val onTaal: () -> Unit, val onInstellingen: () -> Unit)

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
    /** Logo-rij weglaten (bv. als het toetsenbord open is en elke centimeter telt). */
    compact: Boolean = false,
    inhoud: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Papier).safeDrawingPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
        if (!compact) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("↗", color = Donker, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text("BinnenNav", color = Donker, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(
                "NL · FR · EN", color = Inkt, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Vlak).clickable(role = Role.Button) { kop.onTaal() }
                    .heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 16.dp),
            )
            Spacer(Modifier.width(8.dp))
            // Instellingen: taal, student/docent, rolstoel, licht/donker, recente bestemmingen.
            RondeKnop(Icons.Default.Settings, kop.instellingen) { kop.onInstellingen() }
        }
        if (!compact) Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(48.dp)) {
            if (onTerug != null) {
                // 48 dp aanraakvlak, het pijltje zelf blijft 28 dp.
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack, "Terug", tint = Inkt,
                    modifier = Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { onTerug() }.padding(10.dp),
                )
                Spacer(Modifier.width(8.dp))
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
        colors = ButtonDefaults.buttonColors(containerColor = Donker, contentColor = OpDonker, disabledContainerColor = Rand, disabledContentColor = Grijs),
    ) {
        Text(tekst, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
    }
}

/** Kaartje van de plattegrond in een zachtgroen kader, zoals in het ontwerp. */
@Composable
private fun KaartVak(
    model: NavModel, verdieping: Int, route: List<Knoop>, hoogte: Dp,
    positie: be.ehb.binnennav.model.Vec2? = null, richting: be.ehb.binnennav.model.Vec2? = null,
) {
    Box(Modifier.fillMaxWidth().height(hoogte).clip(Rond).background(Zacht).padding(8.dp)) {
        PlanKaart(model.graaf, verdieping, route, Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)), positie = positie, richting = richting)
        Text(
            model.graaf.naam(verdieping), color = Grijs, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                .clip(RoundedCornerShape(8.dp)).background(Vlak.copy(alpha = 0.85f)).padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/**
 * Instructie in een limoen vak: pijl-icoon, afstand in groot, wat je moet doen.
 * Bocht vlak voor je: "Nu" (met een tik). Volgt er kort daarna nog een bocht, dan staat die eronder ("Daarna rechtsaf").
 * liveRegion: VoiceOver/TalkBack lezen elke nieuwe instructie vanzelf voor.
 */
@Composable
private fun InstructieVak(i: Instructie?, doelTekst: String, t: Teksten, etiket: String?) {
    val bochtNu = i != null && i.afslag != Afslag.rechtdoor && i.meter <= 3
    if (bochtNu) Tril(i, HapticFeedbackType.LongPress)
    Vak(Limoen, Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        etiket?.let { Etiket(it, Inkt); Tussen(8.dp) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Donker), contentAlignment = Alignment.Center) {
                Icon(Iconen.afslag(i?.afslag ?: Afslag.rechtdoor), null, tint = Limoen, modifier = Modifier.size(36.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column {
                if (i == null) {
                    Text("…", color = Inkt, fontSize = 26.sp)
                } else {
                    Text(if (bochtNu) t.nu else t.overMeter(afgerond(i.meter)), color = Inkt, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text(t.afslagTekst(i.afslag, doelTekst), color = Inkt, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        i?.daarna?.let { d ->
            Tussen(12.dp)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Donker.copy(alpha = 0.1f)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Iconen.afslag(d), null, tint = Donker, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(t.daarna(d), color = Donker, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
        }
    }
}

/** Resterende afstand + tijd en een voortgangsbalk (1,3 m/s, zoals het overzicht). */
@Composable
private fun Voortgang(model: NavModel, t: Teksten, kleur: Color = Inkt) {
    // Zelfde rekenwijze als het route-overzicht: 1,3 m/s + 30 s per verdieping, naar boven afgerond.
    val verdiepingen = model.doel?.let { d -> model.startKnoop?.let { kotlin.math.abs(d.verdieping - it.verdieping) } } ?: 0
    val seconden = kotlin.math.round(
        model.resterend / RouteOverzicht.LOOPSNELHEID + verdiepingen * RouteOverzicht.SECONDEN_PER_VERDIEPING,
    ).toInt()
    val min = if (seconden < 60) 0 else (seconden + 59) / 60
    Text(t.nogMeter(afgerond(model.resterend)) + "  ·  " + (if (min == 0) t.minderDanMinuut else t.minuten(min)), color = kleur, fontSize = 16.sp)
    Tussen(10.dp)
    LinearProgressIndicator(
        progress = { model.voortgang }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
        color = Donker, trackColor = Rand, drawStopIndicator = {},
    )
}

/**
 * Afstanden afronden zoals een gps: tot 10 m per meter, tot 50 m per 5 m, daarna per 10 m.
 * Zo springt het getal niet bij elke stap.
 */
internal fun afgerond(m: Int): Int = when {
    m < 10 -> m
    m < 50 -> (m + 2) / 5 * 5
    else -> (m + 5) / 10 * 10
}

/** Ronde icoonknop van 48 dp (minimale aanraakgrootte), met een tekst voor VoiceOver/TalkBack. */
@Composable
private fun RondeKnop(icoon: ImageVector, label: String, actief: Boolean = false, actie: () -> Unit) {
    Surface(onClick = actie, shape = CircleShape, color = if (actief) Donker else Zacht, modifier = Modifier.size(48.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icoon, label, tint = if (actief) Limoen else Donker, modifier = Modifier.size(24.dp))
        }
    }
}

/** Filterknop (bv. per verdieping), minstens 48 dp hoog. */
@Composable
private fun Chip(tekst: String, actief: Boolean, actie: () -> Unit) {
    Text(
        tekst, color = if (actief) OpDonker else Donker, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
        modifier = Modifier.clip(CircleShape).background(if (actief) Donker else Zacht)
            .selectable(selected = actief, role = Role.Tab) { actie() }
            .heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 16.dp),
    )
}

/** Laat het toestel één keer kort trillen telkens [sleutel] verandert (en bij het verschijnen). */
@Composable
private fun Tril(sleutel: Any?, soort: HapticFeedbackType) {
    val haptiek = LocalHapticFeedback.current
    LaunchedEffect(sleutel) { haptiek.performHapticFeedback(soort) }
}

// MARK: - 13 · Welkom / voorkeuren

/**
 * Bij de eerste start (welkom) en later via de taalknop bovenaan: taal, wie je bent, rolstoel en licht/donker.
 * Alles wordt meteen toegepast, zodat je het effect ziet terwijl je kiest.
 */
@Composable
private fun VoorkeurenScherm(
    model: NavModel, taal: Taal, weergave: Weergave, o: Ontwerp, kop: Kop,
    kiesTaal: (Taal) -> Unit, kiesWeergave: (Weergave) -> Unit,
) {
    val t = taal.teksten()
    val eerste = model.eersteStart
    val klaar = {
        model.ingesteld()
        model.taalGekozen()
    }
    Pagina(
        kop, if (eerste) t.welkomTitel else t.voorkeurenTitel,
        onTerug = if (eerste) null else klaar,
        knop = (if (eerste) "${t.beginnen}  →" else t.klaar) to klaar,
    ) {
        Titel(if (eerste) t.welkomTitel else t.voorkeurenTitel)
        Tussen(8.dp)
        Uitleg(t.welkomUitleg)

        Tussen(24.dp)
        Etiket(t.taalKop.uppercase(), Grijs)
        Tussen(10.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            for (tl in Taal.entries) Chip("${tl.vlag}  ${tl.naam}", tl == taal) { kiesTaal(tl) }
        }

        Tussen(24.dp)
        Etiket(t.wieBenJe.uppercase(), Grijs)
        Tussen(10.dp)
        val g = model.gebruiker
        Keuze(t.student, t.studentUitleg, !g.docent) { model.zetGebruiker(g.copy(docent = false)) }
        Tussen(10.dp)
        Keuze(t.docent, t.docentUitleg, g.docent) { model.zetGebruiker(g.copy(docent = true)) }
        Tussen(10.dp)
        Row(
            Modifier.fillMaxWidth().clip(Rond).background(if (g.rolstoel) Limoen else Vlak)
                .toggleable(value = g.rolstoel, role = Role.Switch) { model.zetGebruiker(g.copy(rolstoel = it)) }
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Iconen.Rolstoel, null, tint = Donker, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(t.rolstoel, color = Inkt, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(t.rolstoelUitleg, color = Grijs, fontSize = 14.sp)
            }
            Switch(
                checked = g.rolstoel, onCheckedChange = null,
                colors = SwitchDefaults.colors(checkedTrackColor = Donker, checkedThumbColor = OpDonker),
            )
        }

        Tussen(24.dp)
        Etiket(t.weergaveKop.uppercase(), Grijs)
        Tussen(10.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            for (w in Weergave.entries) Chip(t.weergaveNaam(w), w == weergave) { kiesWeergave(w) }
        }
        if (!eerste) {
            Tussen(24.dp)
            Etiket(t.gegevensKop.uppercase(), Grijs)
            Tussen(10.dp)
            val heeftRecent = model.recent.isNotEmpty()
            Row(
                Modifier.fillMaxWidth().clip(Rond).background(Vlak)
                    .clickable(enabled = heeftRecent, role = Role.Button) { model.wisRecent() }.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Iconen.Klok, null, tint = if (heeftRecent) Donker else Grijs, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(14.dp))
                Text(
                    if (heeftRecent) t.recentWissen else t.recentLeeg,
                    color = if (heeftRecent) Inkt else Grijs, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Tussen(16.dp)
    }
}

// MARK: - 13 · Taal kiezen

@Composable
private fun TaalScherm(model: NavModel, taal: Taal, o: Ontwerp, kop: Kop, kiesTaal: (Taal) -> Unit) {
    val eerste = model.eersteStart
    val terug: (() -> Unit)? = if (eerste) null else ({ model.taalGekozen() })
    Pagina(kop, o.kTaal, onTerug = terug, link = terug?.let { o.terug to it }) {
        Titel(o.kiesTaal)
        Tussen(12.dp)
        Uitleg(o.andereTalen)
        Tussen(20.dp)
        for (tl in Taal.entries) {
            PijlKeuze("${tl.vlag}  ${tl.naam}", null, tl == taal) {
                kiesTaal(tl)
                if (eerste) model.toonProfiel() else model.taalGekozen()
            }
            Tussen(12.dp)
        }
        if (!eerste) {
            Tussen(8.dp)
            Vak(Vlak) {
                Text(o.routeBewaard, color = Inkt, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Tussen(4.dp)
                Uitleg(o.routeBewaardUitleg)
            }
        }
    }
}

// MARK: - 14 · Profiel kiezen

@Composable
private fun ProfielScherm(model: NavModel, t: Teksten, o: Ontwerp, kop: Kop) {
    val g = model.gebruiker
    Pagina(kop, o.kProfiel, onTerug = { model.toonTaalKiezen() }, link = o.terug to { model.toonTaalKiezen() }) {
        Titel(t.wieBenJe)
        Tussen(12.dp)
        Uitleg(o.profielUitleg)
        Tussen(20.dp)
        PijlKeuze(t.student, t.studentUitleg, !g.docent && !g.rolstoel) { model.profielGekozen(Gebruiker(docent = false, rolstoel = false)) }
        Tussen(12.dp)
        PijlKeuze(t.docent, t.docentUitleg, g.docent && !g.rolstoel) { model.profielGekozen(Gebruiker(docent = true, rolstoel = false)) }
        Tussen(12.dp)
        PijlKeuze(o.rolstoelgebruiker, t.rolstoelUitleg, g.rolstoel, Iconen.Rolstoel) {
            model.profielGekozen(Gebruiker(docent = false, rolstoel = true))
        }
        Tussen(20.dp)
        Vak(Vlak) {
            Text(o.laterWijzigen, color = Inkt, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Tussen(4.dp)
            Uitleg(o.laterWijzigenUitleg)
        }
    }
}

/** Grote rij met pijl: één tik kiest en gaat meteen verder (schermen 13 en 14). */
@Composable
private fun PijlKeuze(titel: String, uitleg: String?, actief: Boolean, icoon: ImageVector? = null, kies: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(Rond).background(if (actief) Limoen else Vlak)
            .border(2.dp, if (actief) Donker else Rand, Rond)
            .clickable(role = Role.Button, onClick = kies).heightIn(min = 64.dp).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icoon != null) {
            Icon(icoon, null, tint = Donker, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(titel, color = Donker, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            if (uitleg != null) Text(uitleg, color = Grijs, fontSize = 14.sp)
        }
        Text("→", color = Donker, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Grote keuzerij (één van meerdere), zoals de lokaalrijen. */
@Composable
private fun Keuze(titel: String, uitleg: String, actief: Boolean, kies: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(Rond).background(if (actief) Limoen else Vlak)
            .border(2.dp, if (actief) Donker else Rand, Rond)
            .selectable(selected = actief, role = Role.RadioButton, onClick = kies).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titel, color = Inkt, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(uitleg, color = Grijs, fontSize = 14.sp)
        }
        if (actief) Icon(Icons.Default.Check, null, tint = Donker)
    }
}

// MARK: - Scannen (enkel met AR: camera blijft zichtbaar)

@Composable
private fun ScanScherm(model: NavModel, t: Teksten, o: Ontwerp, taal: Taal, onHandmatig: () -> Unit) {
    val status = when (val s = model.scanStatus) {
        ScanStatus.Zoeken -> if (!model.trackingGoed) t.bewegen else t.zoekQr
        is ScanStatus.Gevonden -> t.qrGevonden(s.naam)
        is ScanStatus.TeVer -> t.qrTeVer(s.naam)
        is ScanStatus.Plat -> t.qrPlat(s.naam)
        is ScanStatus.Onbekend -> t.qrOnbekend(s.code)
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Vak(Vlak) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("↗ BinnenNav", color = Donker, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                    taal.vlag, fontSize = 22.sp,
                    modifier = Modifier.clip(CircleShape).background(Zacht).clickable { model.toonTaalKiezen() }.padding(8.dp),
                )
                Spacer(Modifier.width(8.dp))
                RondeKnop(Icons.Default.Settings, t.voorkeurenTitel) { model.toonTaalKeuze() }
            }
            Tussen(8.dp)
            Titel(t.scanTitel, 26)
            Etiket("${o.campus}  /  ${o.kStart}", Grijs)
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            // Zoeker: limoen tijdens het zoeken, donkergroen zodra de code gevonden is, oranje bij een probleem.
            // De ring vult zich terwijl de metingen binnenkomen (in plaats van "(2/4)" in tekst).
            val scan = model.scanStatus
            val kaderKleur by animateColorAsState(
                when (scan) {
                    is ScanStatus.Gevonden -> Donker
                    is ScanStatus.TeVer, is ScanStatus.Onbekend, is ScanStatus.Plat -> Oranje
                    ScanStatus.Zoeken -> LimoenFel
                }
            )
            val voortgang by animateFloatAsState(if (scan is ScanStatus.Gevonden) scan.aantal.toFloat() / scan.nodig else 0f)
            Box(Modifier.size(230.dp).border(4.dp, kaderKleur, RoundedCornerShape(28.dp)))
            if (voortgang > 0f) {
                CircularProgressIndicator(
                    progress = { voortgang }, modifier = Modifier.size(72.dp),
                    color = LimoenFel, trackColor = Color.White.copy(alpha = 0.3f), strokeWidth = 6.dp,
                )
            }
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
            Vak(Vlak, Modifier.clickable { gekozen = null; zoek = "" }) {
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
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = waarde, onValueChange = wijzig, modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(hint, fontSize = 18.sp) }, singleLine = true, shape = KnopVorm,
        // "Zoek" op het toetsenbord sluit het toetsenbord: dan zie je de resultaten en de knop.
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        textStyle = MaterialTheme.typography.titleLarge.copy(color = Inkt),
        leadingIcon = { Icon(Icons.Default.Search, null, tint = Inkt) },
        trailingIcon = { if (waarde.isNotEmpty()) IconButton(onClick = { wijzig("") }) { Icon(Icons.Default.Close, "Wissen") } },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Donker, unfocusedBorderColor = Donker,
            focusedContainerColor = Vlak, unfocusedContainerColor = Vlak,
        ),
    )
}

@Composable
private fun LokaalRij(naam: String, onder: String, actief: Boolean, extra: String? = null, kies: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(Rond).background(if (actief) Limoen else Vlak).clickable { kies() }.padding(18.dp)) {
        Text(naam, color = Inkt, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Tussen(4.dp)
        Text(onder, color = if (actief) Inkt else Grijs, fontSize = 16.sp)
        extra?.let { Text(it, color = Inkt, fontSize = 14.sp) }
    }
}

// MARK: - 01 · Start bij …

@Composable
private fun BevestigScherm(model: NavModel, knoop: Knoop, t: Teksten, o: Ontwerp, kop: Kop, onElders: () -> Unit) {
    Tril(knoop.id, HapticFeedbackType.Confirm)
    Pagina(
        kop, o.kStart, onTerug = null,
        knop = "${t.jaIkStaHier}  →" to { model.bevestig() },
        link = o.ergensAnders to onElders,
    ) {
        Titel(o.startTitel)
        Tussen(12.dp)
        Uitleg(o.startUitleg)
        Tussen(20.dp)
        // Met AR: je echte positie en kijkrichting volgens de QR-code. Klopt de kegel niet, dan is de muurrichting
        // van deze code verkeerd: een kwartslag draaien (per code onthouden) lost dat op.
        val metAr = model.heeftAr && model.kaartRichting != null
        KaartVak(
            model, knoop.verdieping, listOf(knoop), if (metAr) 220.dp else 170.dp,
            positie = model.kaartPositie ?: knoop.positie, richting = model.kaartRichting,
        )
        if (metAr) {
            Tussen(10.dp)
            Uitleg(t.richtingCheck)
            Tussen(8.dp)
            OutlinedButton(onClick = { model.draaiStart() }, shape = KnopVorm, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("↻  " + t.draaiKaart, color = Donker, fontWeight = FontWeight.SemiBold)
            }
            if (model.startCorrectie != 0) Text(t.gedraaid(model.startCorrectie), color = Grijs, fontSize = 13.sp)
        }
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
    // null = alle verdiepingen. Met ±470 lokalen is scrollen anders eindeloos.
    var verdieping by remember { mutableStateOf<Int?>(null) }
    val verdiepingen = remember { model.graaf.lokalen.map { it.verdieping }.distinct().sorted() }
    val lijst = remember(zoek, verdieping) {
        model.graaf.zoekLokalen(zoek).filter { it.id != start?.id && (verdieping == null || it.verdieping == verdieping) }
    }
    // Recente bestemmingen enkel als je (nog) niet zoekt of filtert.
    val recent = if (zoek.isEmpty() && verdieping == null) model.recent.filter { it.id != start?.id } else emptyList()
    val doel = gekozen?.takeIf { it in lijst || it in recent } ?: lijst.singleOrNull()
    // Met het toetsenbord open is er weinig plaats: dan enkel zoekveld, resultaten en de knop.
    val toetsenbord = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val focus = LocalFocusManager.current
    val lijstStand = rememberLazyListState()
    LaunchedEffect(lijstStand.isScrollInProgress) { if (lijstStand.isScrollInProgress) focus.clearFocus() }
    Pagina(
        kop, if (zoek.isEmpty()) o.kBestemming else o.kZoeken, onTerug = { model.opnieuwScannen() },
        knop = (doel?.let { o.routeNaar(it.naam) } ?: o.routeNaar("…")) + "  →" to { doel?.let { model.kiesBestemming(it) } },
        knopActief = doel != null,
        link = if (toetsenbord) null else o.hulpNodig to { model.hulpOpen = true },
        scroll = false,
        compact = toetsenbord,
    ) {
        if (!toetsenbord) {
            Titel(if (zoek.isEmpty()) t.waarNaartoe else o.kiesLokaal)
            Tussen(8.dp)
            start?.let { Uitleg(o.jeVertrektBij(it.naam, model.graaf.plek(it, o))) }
            Tussen(16.dp)
        }
        ZoekVeld(zoek, t.zoekLokaal.substringBefore(" (")) { zoek = it; gekozen = null }
        if (!toetsenbord) {
            Tussen(10.dp)
            Uitleg(if (zoek.isEmpty()) o.zoekVoorbeeld else o.spatiesUitleg)
        }
        Tussen(12.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Chip(t.alle, verdieping == null) { verdieping = null; gekozen = null }
            for (v in verdiepingen) Chip(model.graaf.naam(v), verdieping == v) { verdieping = if (verdieping == v) null else v; gekozen = null }
        }
        Tussen(16.dp)
        // Scrollen of een lokaal kiezen sluit het toetsenbord, zodat de knop "Route naar …" zichtbaar wordt.
        LazyColumn(Modifier.weight(1f), state = lijstStand, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (recent.isNotEmpty()) {
                item(key = "kop-recent") { Etiket(t.recent.uppercase(), Grijs) }
                items(recent, key = { "recent-" + it.id }) { k ->
                    LokaalRij(k.naam, model.graaf.plek(k, o), actief = k == doel) { gekozen = k; focus.clearFocus() }
                }
                item(key = "tussen-recent") { Tussen(6.dp) }
            }
            item(key = "kop-lijst") { Etiket(if (zoek.isEmpty() && verdieping == null) o.suggesties else o.gevonden(lijst.size), Grijs) }
            if (lijst.isEmpty()) item { Uitleg(t.geenResultaten) }
            items(lijst.take(80), key = { it.id }) { k ->
                LokaalRij(k.naam, model.graaf.plek(k, o), actief = k == doel) { gekozen = k; focus.clearFocus() }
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
        // Profiel (zoals in de routecalculator): bepaalt trap/lift en welke gangen/lokalen mogen. Wijzigen via de voorkeuren.
        Vak(Vlak, Modifier.clickable(role = Role.Button) { model.toonTaalKeuze() }) {
            Etiket(t.profielTitel.uppercase(), Grijs)
            Tussen(6.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (model.gebruiker.rolstoel) {
                    Icon(Iconen.Rolstoel, null, tint = Donker, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(t.profielNaam(model.gebruiker), color = Inkt, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(t.wijzigen, color = Donker, fontWeight = FontWeight.SemiBold)
            }
            Tussen(4.dp)
            // Kort houden: het overzicht moet met de kaart erbij op één scherm passen.
            Text(t.profielUitleg(model.gebruiker, ov?.gebruiktTrap == true), color = Grijs, fontSize = 14.sp, lineHeight = 19.sp)
        }
        if (ov != null) {
            // Kaart per verdieping; tabjes enkel als de route over meer verdiepingen loopt.
            val delen = ov.delen.filter { it.knopen.size > 1 || it === ov.delen.first() || it === ov.delen.last() }
            var gekozenVerdieping by remember(ov) { mutableStateOf(delen.first().verdieping) }
            Tussen(14.dp)
            if (delen.size > 1) {
                // Genummerde stappen met een trap/lift ertussen, zodat duidelijk is dat de meters per verdieping gelden.
                Etiket(t.routePerVerdieping.uppercase(), Grijs)
                Tussen(8.dp)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    delen.forEachIndexed { nr, d ->
                        if (nr > 0) {
                            Icon(
                                if (ov.gebruiktLift) Iconen.Lift else Iconen.Trap, null, tint = Grijs,
                                modifier = Modifier.padding(horizontal = 6.dp).size(20.dp),
                            )
                        }
                        val actief = d.verdieping == gekozenVerdieping
                        Text(
                            "${nr + 1}. ${model.graaf.naam(d.verdieping)} · ${d.meter.toInt()} m",
                            color = if (actief) OpDonker else Donker, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                            modifier = Modifier.clip(CircleShape).background(if (actief) Donker else Zacht)
                                .selectable(selected = actief, role = Role.Tab) { gekozenVerdieping = d.verdieping }
                                .heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 14.dp),
                        )
                    }
                }
                Tussen(8.dp)
            }
            KaartVak(model, gekozenVerdieping, ov.route, 220.dp)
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
        InstructieVak(i, doelTekst, t, etiket = null)
        Tussen(12.dp)
        Voortgang(model, t)
        Tussen()
        // Uitleg vóór de kaart: op kleinere schermen viel hij anders net onder de rand (en de kaart vangt het vegen op).
        Text(if (tussen != null) o.kijkVoorJe else o.controleerDeur, color = Inkt, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Tussen(4.dp)
        Uitleg(o.nietLive)
        Tussen()
        KaartVak(model, model.startKnoop?.verdieping ?: doel.verdieping, model.route, 220.dp)
    }
}

// MARK: - Onderweg met AR: camera met pijlen, kaartje meebewegend

@Composable
private fun ArNavigatieScherm(model: NavModel, t: Teksten, o: Ontwerp) {
    val doel = model.doel ?: return
    val tussen = model.tussenDoel
    val doelTekst = if (tussen != null) t.naarTrap(tussen.soort == KnoopSoort.lift, model.graaf.naam(model.volgendeVerdieping ?: doel.verdieping)) else doel.naam
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        InstructieVak(model.instructie, doelTekst, t, etiket = if (model.stappen > 1) o.stap(model.stap, model.stappen) else null)
        // Tracking kwijt (te snel bewogen, witte muur, te donker): pijlen kunnen dan verschuiven.
        if (!model.trackingGoed) {
            Tussen(8.dp)
            Surface(shape = Rond, color = Color.Black.copy(alpha = 0.6f)) { Text(t.bewegen, color = Color.White, modifier = Modifier.padding(14.dp)) }
        }
        Tussen(8.dp)
        BetrouwbaarheidRij(model, t)
        if (model.herkalibreren) {
            // Wachten op een QR-code of deurbordje; die telt dan volledig, ook ver van de schatting.
            Tussen(8.dp)
            Surface(shape = Rond, color = Vlak.copy(alpha = 0.95f), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = Donker, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(t.herkalibrerenUitleg, color = Inkt, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { model.hulpOpen = true }) { Text(t.geenCodeInZicht, color = Donker) }
                        TextButton(onClick = { model.stopHerkalibreren() }) { Text(t.annuleren, color = Donker, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        } else if (model.herijkAdvies && model.trackingGoed && !model.vanRoute) {
            // Plaats onzeker (lang geen code, of net na een trap): vragen om bij een deur te scannen.
            Tussen(8.dp)
            Surface(shape = Rond, color = Vlak.copy(alpha = 0.92f), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (model.naTrap) Iconen.Trap else Iconen.Deur, null, tint = Donker, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(if (model.naTrap) t.naTrapScan else t.herijkAdvies, color = Inkt, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        // Korte bevestiging na elke herijking onderweg (QR-code, deurbordje).
        var toonBijgesteld by remember { mutableStateOf(false) }
        LaunchedEffect(model.bijgesteld) {
            if (model.bijgesteld == 0) return@LaunchedEffect
            toonBijgesteld = true
            delay(2500)
            toonBijgesteld = false
        }
        val soort = model.laatsteAnker
        if (toonBijgesteld && soort != null) {
            Tril(model.bijgesteld, HapticFeedbackType.Confirm)
            Tussen(8.dp)
            Surface(shape = Rond, color = Donker.copy(alpha = 0.92f), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Check, null, tint = LimoenFel, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(t.bijgesteld(soort), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (model.vanRoute) {
            Tussen(8.dp)
            Tril(Unit, HapticFeedbackType.Reject)
            Surface(shape = Rond, color = Oranje, modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { model.hulpOpen = true }) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, null, tint = Inkt)
                    Spacer(Modifier.width(10.dp))
                    Text(t.vanRoute, color = Inkt, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        // Rechtop = camera + meebewegend kaartje; toestel plat of kaartknop = grote kaart.
        var kaartOpen by remember { mutableStateOf(false) }
        val groteKaart = kaartOpen || model.toestelPlat
        Tussen(12.dp)
        if (!groteKaart) {
            // Pijlen buiten beeld: grote draaipijl in het midden van het camerabeeld.
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val d = model.draai
                if (d != Draai.geen && !model.vanRoute) {
                    Tril(d, HapticFeedbackType.TextHandleMove)
                    Column(
                        Modifier.clip(Rond).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 20.dp, vertical = 14.dp)
                            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            when (d) { Draai.links -> Iconen.Links; Draai.rechts -> Iconen.Rechts; else -> Iconen.Rechtdoor },
                            null, tint = LimoenFel,
                            modifier = Modifier.size(64.dp).then(if (d == Draai.om) Modifier.rotate(180f) else Modifier),
                        )
                        Text(t.draai(d), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        PlanKaart(
            model.graaf, model.startKnoop?.verdieping ?: doel.verdieping, model.route,
            // Plaats onzeker: het kaartje wordt groter, als terugval voor de pijlen (die dan minder ver reiken).
            Modifier.fillMaxWidth().then(
                if (groteKaart) Modifier.weight(1f)
                else Modifier.height(if (model.betrouwbaarheid == Betrouwbaarheid.laag) 250.dp else 170.dp)
            ).clip(Rond).border(1.dp, Rand, Rond),
            positie = model.kaartPositie, richting = model.kaartRichting, volg = !groteKaart,
            afgelegd = model.afgelegd, knoppen = t.kaartKnoppen,
        )
        Tussen(12.dp)
        Vak(Vlak) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(doel.naam, color = Inkt, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                RondeKnop(Iconen.Kaart, t.kaart, actief = kaartOpen) { kaartOpen = !kaartOpen }
                Spacer(Modifier.width(8.dp))
                RondeKnop(Iconen.Hulp, t.hulp) { model.hulpOpen = true }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { model.terugNaarBestemming() }, colors = ButtonDefaults.buttonColors(containerColor = Rood),
                    shape = KnopVorm, modifier = Modifier.height(48.dp),
                ) { Text(t.stop, fontWeight = FontWeight.SemiBold) }
            }
            Tussen(8.dp)
            Voortgang(model, t, Grijs)
        }
    }
}

/**
 * Hoe zeker is je plaats? Gekleurd bolletje + tekst, en de knop "Herkalibreren" (wacht op de volgende
 * QR-code of het volgende deurbordje en vertrouwt die dan volledig).
 */
@Composable
private fun BetrouwbaarheidRij(model: NavModel, t: Teksten) {
    val b = model.betrouwbaarheid
    val kleur by animateColorAsState(
        when (b) {
            Betrouwbaarheid.goed -> Color(0xFF2E9E5B)
            Betrouwbaarheid.matig -> Oranje
            Betrouwbaarheid.laag -> Color(0xFFD64545)
        }
    )
    Surface(shape = Rond, color = Color.Black.copy(alpha = 0.55f)) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(kleur))
            Spacer(Modifier.width(8.dp))
            Text(
                t.betrouwbaarheid(b), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Spacer(Modifier.width(4.dp))
            if (!model.herkalibreren) {
                TextButton(onClick = { model.herkalibreer() }) {
                    Text(t.herkalibreren, color = LimoenFel, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Spacer(Modifier.height(48.dp))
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (lift) Iconen.Lift else Iconen.Trap, null, tint = Limoen, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Etiket(if (lift) o.drukOp else o.gaNaar, Limoen)
            }
            Text(s.naarVerdieping.toString(), color = OpDonker, fontSize = 88.sp, fontWeight = FontWeight.SemiBold)
            Text(naar, color = OpDonker, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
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
    Tril(doel.id, HapticFeedbackType.Confirm)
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
                color = OpDonker, fontSize = 30.sp, fontWeight = FontWeight.SemiBold,
            )
            Tussen(8.dp)
            Text(doel.naam, color = OpDonker, fontSize = 56.sp, fontWeight = FontWeight.SemiBold)
            Tussen(8.dp)
            Text(model.graaf.plek(doel, o), color = OpDonker, fontSize = 16.sp)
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
        Vak(Vlak) {
            Text("2   ${o.hulpStap2Titel}", color = Inkt, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Tussen(6.dp)
            Uitleg(o.hulpStap2(model.doel?.naam))
        }
        Tussen()
        Uitleg(o.hulpQr)
    }
}
