package dev.arranque.musica.presentation

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider

/*
 * Componentes de toda la app que cambian con el estilo (Ajustes → Apariencia → Estilo de la aplicación). En Material
 * son los de siempre; en Cristal, diálogos y hojas de vidrio, menús translúcidos, botones tintados, campos rellenos,
 * deslizadores finos con el punto blanco y barras de progreso redondeadas; en Escena, superficies grises planas y poco
 * redondeadas, botones de píldora con filo blanco, líneas finas y el verde solo en lo elegido. Así cada pantalla no
 * tiene que preguntar por el estilo.
 */

/** Grises de Escena: el de las hojas y el de los menús y diálogos, algo más claro. */
private val HojaEscena = Color(0xFF1F1F1F)
private val MenuEscena = Color(0xFF282828)
private val FiloEscena = Color(0xFF7C7C7C)

/** Filo del vidrio: blanco tenue en oscuro, negro tenue en claro. */
private val FiloApp: Color get() = if (Paleta.datos.oscuro) Color.White else Color.Black

/** true si el sistema puede desenfocar lo que hay detrás de una ventana (Android 12+ y sin ahorro de batería extremo). */
@Composable
private fun desenfoqueDeVentanas(): Boolean {
    val ctx = LocalContext.current
    return remember(ctx) { Build.VERSION.SDK_INT >= 31 && ctx.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true }
}

/** Dentro de un diálogo o una hoja: desenfoca la app que queda detrás, como el vidrio de iOS. */
@Composable
private fun DesenfocarDetras(radio: Int = 60) {
    val vista = LocalView.current
    DisposableEffect(vista) {
        val ventana = (vista.parent as? DialogWindowProvider)?.window
        if (ventana != null && Build.VERSION.SDK_INT >= 31) {
            ventana.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            ventana.attributes = ventana.attributes.also { it.blurBehindRadius = radio }
        }
        onDispose { ventana?.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND) }
    }
}

/**
 * Fondo de los diálogos en Cristal: apenas translúcido (con mucha transparencia, el texto se pierde contra la portada
 * difuminada). Sin desenfoque detrás, opaco.
 */
@Composable
private fun fondoVidrio(): Color {
    val t = Ajustes.transparenciaVidrio
    val alfa = if (desenfoqueDeVentanas()) (0.95f - 0.1f * t).coerceIn(0.85f, 0.95f) else 0.98f
    return Paleta.Elevada.copy(alpha = alfa)
}

/** Diálogo de la app (el AlertDialog de Material, con vidrio en Cristal). */
@Composable
fun Dialogo(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape? = null,
    containerColor: Color = Paleta.Elevada,
) {
    if (esEscena) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onDismissRequest, confirmButton = confirmButton, modifier = modifier, dismissButton = dismissButton,
            title = title, text = text, shape = shape ?: RoundedCornerShape(12.dp), containerColor = MenuEscena, tonalElevation = 0.dp,
            titleContentColor = Paleta.Texto, textContentColor = Paleta.TextoSec,
        )
        return
    }
    if (!esCristal) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onDismissRequest, confirmButton = confirmButton, modifier = modifier, dismissButton = dismissButton,
            title = title, text = text, shape = shape ?: androidx.compose.material3.AlertDialogDefaults.shape, containerColor = containerColor,
        )
        return
    }
    val forma = shape ?: if (esPrisma) Curvas.flotante else RoundedCornerShape(26.dp)
    // El desenfoque va con los botones, que siempre están (el título puede faltar).
    val botones: @Composable () -> Unit = { DesenfocarDetras(); confirmButton() }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismissRequest, confirmButton = botones,
        modifier = modifier.entradaMuelle(origenArriba = false).border(0.5.dp, FiloApp.copy(alpha = 0.16f), forma),
        dismissButton = if (esPrisma && dismissButton != null) ({ SinAcento(dismissButton) }) else dismissButton, title = title, text = text, shape = forma, containerColor = fondoVidrio(), tonalElevation = 0.dp,
        titleContentColor = Paleta.Texto, textContentColor = Paleta.TextoSec,
    )
}

/** En Prisma, lo que no es la acción principal no lleva el acento, tampoco en los botones de texto. */
@Composable
private fun SinAcento(contenido: @Composable () -> Unit) =
    MaterialTheme(MaterialTheme.colorScheme.copy(primary = Paleta.Texto), content = contenido)

/** Hoja inferior de la app: en Cristal, de vidrio, más redondeada y con un asa fina. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Hoja(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    sheetMaxWidth: Dp = BottomSheetDefaults.SheetMaxWidth,
    containerColor: Color = Flotantes.Fondo,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (esEscena) {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest, modifier = modifier, sheetState = sheetState, sheetMaxWidth = sheetMaxWidth,
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp), containerColor = HojaEscena, contentColor = Paleta.Texto, tonalElevation = 0.dp,
            scrimColor = Color.Black.copy(alpha = 0.6f),
            dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 12.dp).width(36.dp).height(4.dp).clip(CircleShape).background(FiloEscena)) },
            content = content,
        )
        return
    }
    if (!esCristal) {
        ModalBottomSheet(onDismissRequest = onDismissRequest, modifier = modifier, sheetState = sheetState, sheetMaxWidth = sheetMaxWidth, containerColor = containerColor, content = content)
        return
    }
    val radio = if (esPrisma) 32.dp else 30.dp
    val forma = RoundedCornerShape(topStart = radio, topEnd = radio)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest, modifier = modifier, sheetState = sheetState, sheetMaxWidth = sheetMaxWidth,
        // La hoja va casi opaca y sin desenfocar la pantalla: si no, no se distingue dónde empieza y dónde acaba.
        // En Prisma es de cristal, y ahí la pantalla sí se desenfoca y se ve a través; el filo de luz marca dónde empieza.
        shape = forma, containerColor = if (esPrisma) fondoVidrio() else Paleta.Elevada.copy(alpha = 0.98f), contentColor = Paleta.Texto, tonalElevation = 0.dp, scrimColor = Color.Black.copy(alpha = 0.45f),
        dragHandle = {
            if (esPrisma) DesenfocarDetras()
            Box(Modifier.padding(top = 8.dp, bottom = if (esPrisma) 16.dp else 10.dp).width(36.dp).height(5.dp).clip(CircleShape).background(FiloApp.copy(alpha = 0.28f)))
        },
        content = { Column(Modifier.entradaMuelle(origenArriba = true)) { content() } },
    )
}

/** Menú desplegable: en Cristal, translúcido y con filo fino. */
@Composable
fun Menu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = Flotantes.FormaMenu,
    containerColor: Color = Flotantes.Fondo,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (esEscena) DropdownMenu(
        expanded = expanded, onDismissRequest = onDismissRequest, modifier = modifier, shape = shape, containerColor = MenuEscena,
        tonalElevation = 0.dp, shadowElevation = 12.dp, content = content,
    )
    else if (!esCristal) DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, modifier = modifier, shape = shape, containerColor = containerColor, content = content)
    else DropdownMenu(
        expanded = expanded, onDismissRequest = onDismissRequest, modifier = modifier, shape = shape, containerColor = Paleta.Elevada.copy(alpha = 0.96f),
        tonalElevation = 0.dp, shadowElevation = if (esPrisma) 0.dp else 12.dp, border = BorderStroke(0.5.dp, FiloApp.copy(alpha = 0.14f)), content = content,
    )
}

/**
 * Opción de un menú de elección (orden, vista, tipo…). La elegida: en Material, con el texto en el acento; en
 * Cristal, con una ✓ a la derecha, como en iOS; en Escena, en verde y también con su ✓.
 */
@Composable
fun OpcionMenu(texto: String, elegida: Boolean, onClick: () -> Unit) {
    if (esEscena) DropdownMenuItem(
        text = { Text(texto, color = if (elegida) Paleta.Primario else Paleta.Texto, fontWeight = FontWeight.SemiBold) },
        onClick = onClick,
        trailingIcon = { if (elegida) Icon(Iconos.Check, "Elegida", Modifier.size(18.dp), tint = Paleta.Primario) else Box(Modifier.size(18.dp)) },
    )
    else if (!esCristal) DropdownMenuItem(text = { Text(texto, color = if (elegida) Paleta.Primario else Paleta.Texto) }, onClick = onClick)
    else DropdownMenuItem(
        text = { Text(texto, color = Paleta.Texto, fontWeight = if (elegida) FontWeight.SemiBold else FontWeight.Normal) },
        onClick = onClick,
        trailingIcon = { if (elegida) Icon(Iconos.Check, "Elegida", Modifier.size(18.dp), tint = Paleta.Primario) else Box(Modifier.size(18.dp)) },
    )
}

/** El borde fino de las tarjetas. En Escena no hay: se distinguen solo por el fondo. */
@Composable
internal fun Modifier.filoTarjeta(color: Color, forma: Shape): Modifier = if (esEscena) this else border(1.dp, color, forma)

/** Botón secundario (el OutlinedButton de Material). En Cristal, cápsula tintada con el acento y sin borde. */
@Composable
fun BotonContorno(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    border: BorderStroke? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (esEscena) {
        OutlinedButton(
            onClick = onClick, modifier = modifier, enabled = enabled, shape = CircleShape,
            border = border ?: BorderStroke(1.dp, FiloEscena.copy(alpha = if (enabled) 1f else 0.4f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Paleta.Texto, disabledContentColor = Paleta.TextoSec.copy(alpha = 0.5f)), content = content,
        )
        return
    }
    if (!esCristal) {
        OutlinedButton(onClick = onClick, modifier = modifier, enabled = enabled, border = border ?: ButtonDefaults.outlinedButtonBorder(enabled), content = content)
        return
    }
    Button(
        onClick = onClick, modifier = modifier, enabled = enabled, shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (esPrisma) Paleta.Tonal else Paleta.Primario.copy(alpha = 0.14f), contentColor = if (esPrisma) Paleta.Texto else Paleta.Primario,
            disabledContainerColor = FiloApp.copy(alpha = 0.06f), disabledContentColor = Paleta.TextoSec.copy(alpha = 0.6f),
        ),
        elevation = null, content = content,
    )
}

/** Botón tonal. En Cristal, cápsula gris translúcida con el texto del tema. */
@Composable
fun BotonTonal(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (esEscena) {
        Button(
            onClick = onClick, modifier = modifier, enabled = enabled, shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White.copy(alpha = 0.12f), contentColor = Paleta.Texto,
                disabledContainerColor = Color.White.copy(alpha = 0.06f), disabledContentColor = Paleta.TextoSec.copy(alpha = 0.5f),
            ),
            elevation = null, content = content,
        )
        return
    }
    if (!esCristal) {
        FilledTonalButton(onClick = onClick, modifier = modifier, enabled = enabled, colors = colors ?: ButtonDefaults.filledTonalButtonColors(), content = content)
        return
    }
    Button(
        onClick = onClick, modifier = modifier, enabled = enabled, shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = FiloApp.copy(alpha = 0.10f), contentColor = Paleta.Texto,
            disabledContainerColor = FiloApp.copy(alpha = 0.05f), disabledContentColor = Paleta.TextoSec.copy(alpha = 0.6f),
        ),
        elevation = null, content = content,
    )
}

/** Campo de texto. En Cristal, relleno y sin borde (salvo que la pantalla ya traiga su forma y colores). */
@Composable
fun CampoTexto(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    shape: Shape? = null,
    colors: TextFieldColors? = null,
) {
    val forma = shape ?: if (esPrisma && singleLine && label == null) CircleShape else if (esCristal) RoundedCornerShape(if (esPrisma) 16.dp else 14.dp) else if (esEscena) RoundedCornerShape(6.dp) else OutlinedTextFieldDefaults.shape
    val colores = colors ?: if (esCristal) OutlinedTextFieldDefaults.colors(
        focusedContainerColor = FiloApp.copy(alpha = 0.08f), unfocusedContainerColor = FiloApp.copy(alpha = 0.06f),
        focusedBorderColor = Paleta.Primario.copy(alpha = 0.6f), unfocusedBorderColor = Color.Transparent,
        cursorColor = Paleta.Primario, focusedLabelColor = Paleta.Primario, unfocusedLabelColor = Paleta.TextoSec,
    ) else if (esEscena) OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Color(0xFF3E3E3E), unfocusedContainerColor = Color(0xFF333333),
        focusedBorderColor = Color.White, unfocusedBorderColor = Color.Transparent,
        cursorColor = Paleta.Primario, focusedLabelColor = Paleta.Texto, unfocusedLabelColor = Paleta.TextoSec,
    ) else OutlinedTextFieldDefaults.colors()
    // Ignis Tube TV: con el mando, pasar por el campo no abre el teclado (antes se abría solo y atrapaba el foco); se
    // abre al pulsar «OK». Y con el foco, el borde va en el color de acento entero, para verlo desde lejos.
    val tele = dev.arranque.musica.tele.Tele.activa
    OutlinedTextField(
        value = value, onValueChange = onValueChange, modifier = modifier, label = label, placeholder = placeholder, leadingIcon = leadingIcon, trailingIcon = trailingIcon,
        keyboardOptions = if (tele) keyboardOptions.copy(showKeyboardOnFocus = false) else keyboardOptions, keyboardActions = keyboardActions, singleLine = singleLine, maxLines = maxLines, minLines = minLines,
        shape = forma, colors = if (tele) colores.copy(focusedIndicatorColor = Paleta.Primario) else colores,
    )
}

/**
 * Buscador de una línea, más bajo que [CampoTexto]: el campo de Material no baja de 56 dp sin recortar el texto. Crece con el
 * tamaño de letra del sistema.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampoBusqueda(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    shape: Shape,
    colors: TextFieldColors,
    modifier: Modifier = Modifier,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val interaccion = remember { MutableInteractionSource() }
    val alto = 44.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    val letra = LocalTextStyle.current.copy(fontSize = if (esPrisma) EstiloTexto.de(15.sp).tamano else 15.sp)   // en Prisma, el mismo que la pista
    BasicTextField(
        value = value, onValueChange = onValueChange, modifier = modifier.height(alto), singleLine = true,
        textStyle = letra.copy(color = Paleta.Texto), cursorBrush = SolidColor(Paleta.Primario),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = keyboardActions,
        interactionSource = interaccion,
    ) { campo ->
        OutlinedTextFieldDefaults.DecorationBox(
            value = value, innerTextField = campo, enabled = true, singleLine = true,
            visualTransformation = VisualTransformation.None, interactionSource = interaccion,
            placeholder = { Text(placeholder, style = letra, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Iconos.Buscar, null, Modifier.size(20.dp), tint = Paleta.TextoSec) },
            trailingIcon = trailingIcon, colors = colors, contentPadding = PaddingValues(horizontal = 12.dp),
            container = { OutlinedTextFieldDefaults.Container(enabled = true, isError = false, interactionSource = interaccion, colors = colors, shape = shape) },
        )
    }
}

/** Deslizador. En Cristal, pista fina y redondeada con el punto blanco, como en iOS; en Escena, aún más fina y con el punto pequeño. */
@Composable
fun Deslizador(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors = SliderDefaults.colors(),
) {
    if (!esCristal && !esEscena) {
        Slider(
            value = value, onValueChange = onValueChange, modifier = modifier, enabled = enabled, valueRange = valueRange,
            steps = steps, onValueChangeFinished = onValueChangeFinished, colors = colors,
        )
        return
    }
    val activo = colors.activeTrackColor.takeIf { it != Color.Unspecified && it.alpha > 0f } ?: Paleta.Primario
    DeslizadorCristal(value, onValueChange, modifier, enabled, valueRange, steps, onValueChangeFinished, activo)
}

/**
 * Deslizador de Cristal y de Escena dibujado a mano (el de Material no deja cambiar el grosor de la pista en esta versión): pista
 * de 5 dp redondeada y punto blanco con sombra. Se toca o se arrastra; con `steps`, el valor salta de paso en paso.
 */
@Composable
private fun DeslizadorCristal(
    value: Float, onValueChange: (Float) -> Unit, modifier: Modifier, enabled: Boolean,
    valueRange: ClosedFloatingPointRange<Float>, steps: Int, onValueChangeFinished: (() -> Unit)?, activo: Color,
) {
    val cambiar by rememberUpdatedState(onValueChange)
    val terminar by rememberUpdatedState(onValueChangeFinished)
    val inicio = valueRange.start
    val rango = valueRange.endInclusive - valueRange.start
    val fraccion = if (rango > 0f) ((value - inicio) / rango).coerceIn(0f, 1f) else 0f
    val escena = esEscena
    val prisma = esPrisma
    val radio = if (escena) 7.dp else if (prisma) 8.dp else 12.dp
    val grosor = if (escena || prisma) 4.dp else 5.dp
    val pista = FiloApp.copy(alpha = if (escena) 0.24f else 0.16f)
    val relleno = if (enabled) activo else FiloApp.copy(alpha = 0.25f)
    fun valorEn(x: Float, ancho: Float, r: Float): Float {
        var f = if (ancho > 2 * r) ((x - r) / (ancho - 2 * r)).coerceIn(0f, 1f) else 0f
        if (steps > 0) f = kotlin.math.round(f * (steps + 1)) / (steps + 1)
        return inicio + f * rango
    }
    BoxWithConstraints(
        modifier.fillMaxWidth().height(if (prisma) Rejilla.toque else 40.dp)
            .pointerInput(enabled, valueRange, steps) {
                if (!enabled) return@pointerInput
                detectTapGestures { o -> cambiar(valorEn(o.x, size.width.toFloat(), radio.toPx())); terminar?.invoke() }
            }
            .pointerInput(enabled, valueRange, steps) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { o -> cambiar(valorEn(o.x, size.width.toFloat(), radio.toPx())) },
                    onDragEnd = { terminar?.invoke() }, onDragCancel = { terminar?.invoke() },
                ) { cambio, _ -> cambio.consume(); cambiar(valorEn(cambio.position.x, size.width.toFloat(), radio.toPx())) }
            }
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange, steps)
                if (enabled) setProgress { v -> cambiar(v.coerceIn(valueRange)); terminar?.invoke(); true }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val ancho = maxWidth
        Canvas(Modifier.fillMaxWidth().height(grosor)) {
            val r = radio.toPx()
            val y = size.height / 2
            val x = r + (size.width - 2 * r) * fraccion
            drawLine(pista, Offset(r, y), Offset(size.width - r, y), size.height, StrokeCap.Round)
            if (fraccion > 0f) drawLine(relleno, Offset(r, y), Offset(x, y), size.height, StrokeCap.Round)
        }
        Box(
            Modifier.offset(x = (ancho - radio * 2) * fraccion).size(radio * 2).shadow(if (escena || prisma) 0.dp else 3.dp, CircleShape)
                // Sin sombra, en blanco se perdería sobre el tema claro.
                .clip(CircleShape).background(if (prisma) (if (enabled) activo else Paleta.TextoSec) else if (enabled) Color.White else Color.White.copy(alpha = 0.7f)),
        )
    }
}

/** Barra de progreso indeterminada. En Cristal, redondeada y con la pista translúcida. */
@Composable
fun BarraProgreso(modifier: Modifier = Modifier, color: Color = Paleta.Primario, trackColor: Color = Paleta.Borde) {
    if (!esCristal && !esEscena) LinearProgressIndicator(modifier = modifier, color = color, trackColor = trackColor)
    else LinearProgressIndicator(modifier = modifier.height(4.dp).clip(CircleShape), color = color, trackColor = FiloApp.copy(alpha = 0.12f), gapSize = 0.dp)
}

/** Barra de progreso con avance. En Cristal, redondeada, sin hueco ni punto final. */
@Composable
fun BarraProgreso(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = Paleta.Primario,
    trackColor: Color = Paleta.Borde,
    drawStopIndicator: (DrawScope.() -> Unit)? = null,
) {
    if (!esCristal && !esEscena) {
        if (drawStopIndicator != null) LinearProgressIndicator(progress = progress, modifier = modifier, color = color, trackColor = trackColor, drawStopIndicator = drawStopIndicator)
        else LinearProgressIndicator(progress = progress, modifier = modifier, color = color, trackColor = trackColor)
    } else LinearProgressIndicator(
        progress = progress, modifier = modifier.clip(CircleShape), color = color, trackColor = trackColor.takeIf { it.alpha < 0.5f } ?: FiloApp.copy(alpha = 0.12f),
        gapSize = 0.dp, drawStopIndicator = {},
    )
}
