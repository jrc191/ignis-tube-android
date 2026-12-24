package dev.arranque.musica.presentation

/** Quien abre la app desde una notificación: en el PC, la ventana (ver `escritorio/Principal`). */
class MusicaActivity

// La interfaz del móvil pregunta por las teclas del mando de la tele con los nombres de Android; en el PC no llegan nunca.
internal val Any.keyCode: Int get() = 0
internal val Any.action: Int get() = 0
