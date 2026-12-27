---
name: hyprtube-ambient
description: Especificación visual obligatoria de HyprTube (diseño "Hypr Ambient"). Úsala SIEMPRE que se toque interfaz, estilos, temas, colores, layouts, componentes, iconos o pantallas de la app, aunque el pedido no mencione diseño.
---

# HyprTube: Hypr Ambient

## Tu rol
Eres implementador, no diseñador. El diseño ya está decidido y aprobado por el usuario. Tu trabajo es reproducirlo en el código existente.

## Fuentes de verdad (léelas antes de escribir código)
1. `references/pantallas.png`: cómo debe verse.
2. `references/mockup-codigo.html`: medidas, colores y estructura (CSS y plantillas).
3. `references/mockup.html`: versión completa para abrir en navegador.

Si este archivo y el mockup se contradicen, detente y pregunta.

## Reglas obligatorias
- NO cambies, "mejores" ni reinterpretes colores, tamaños, radios, espacios, tipografía, iconos, orden o jerarquía.
- NO agregues sombras, degradados, animaciones, emojis, tarjetas ni textos que no estén especificados.
- NO uses los colores ni estilos por defecto de la librería de UI (Material You / color dinámico desactivado).
- NO elimines funciones. Solo cambia la presentación: lógica, reproductor, descargas, navegación y datos quedan intactos.
- Si algo no está definido, NO inventes: pregunta con una frase concreta. Mientras tanto conserva la función actual usando solo los tokens de abajo.
- No instales dependencias sin permiso (la fuente Inter y los iconos también: pregunta antes).

## Tokens (1 px del mockup = 1 dp; texto en sp)
| Token | Valor |
|---|---|
| fondo | #101014 |
| resplandor ambiental | #0F3D29, elipse centrada en x 50 %, y 28 %, transparente al 62 % |
| texto | #EDEDF2 |
| texto secundario | #9A9AA6 |
| superficie (chips, tarjetas) | blanco 7 % |
| miniplayer | #22222A |
| barra inferior | #141419 |
| hoja inferior | #1B1B22 |
| degradado de marca | #33CCFF → #FF4FD8, horizontal |
| icono de pestaña activa | #8F9BFF (texto activo blanco) |
| pista de progreso | blanco 12 % |
| switch apagado | #44444F |
| resplandor de carátula | #19D07A al 40 %, desenfoque 70 |

El color ambiental es FIJO; no lo calcules desde la miniatura.

Tipografía: Inter. Título de pantalla 22 bold; título de canción 17 bold; sección e ítem 15 bold; cuerpo 13; secundario y navegación 11.

Radios: miniaturas 10; miniplayer 14; tarjetas 16; hoja inferior 22 (solo arriba); chips y buscador tipo píldora.

Espacios: margen lateral 18; separación vertical 13 (9 en Explorar); entre chips 7; dentro de filas 11.

## Componentes
- Chip: relleno 8 vertical, 14 horizontal. Seleccionado: fondo #17171D con borde de 1.5 en degradado (nunca relleno sólido).
- Buscador: píldora, relleno 13 × 16.
- Fila de video: miniatura 92×56, título, autor, acción a la derecha.
- Continuar viendo: tarjeta de 220 de ancho, imagen de 108 de alto, barra de 3 con 62 % como EJEMPLO (usa el progreso real).
- Música: carrusel de carátulas 108×108.
- Miniplayer: sobre la barra inferior, margen lateral 8, miniatura 54×38, barra de progreso abajo.
- Barra inferior: Explorar, Biblioteca, Descargas, Ajustes.
- Selector Música/Video: píldora segmentada centrada arriba.
- Controles: aleatorio, anterior, play, siguiente, repetir. Play: círculo 66, fondo #EDEDF2, icono oscuro.
- Acciones: 4 círculos de 46 con etiqueta: Calidad, Velocidad, Temporizador, Descargar.
- Carátula en Modo Música: cuadrada, 290 de 360 de ancho. Video en Modo Video: ancho completo, 16:9.
- Switch: 40×23, encendido con el degradado.
- Zonas táctiles: mínimo 48 aunque el dibujo sea menor.

## Pantallas
Explorar, Modo Música, Modo Video, Biblioteca, Descargas, Ajustes, Pantalla completa, Selector de calidad (panel lateral derecho de 260 en horizontal).

## El mockup es una muestra, no los datos
No copies: la barra de estado falsa (usa la del sistema), títulos, imágenes, porcentajes ni listas de ejemplo. Los textos cortados a mano se truncan con elipsis.

El mockup omite funciones que la app sí tiene y que DEBES conservar, por ejemplo: Favoritos, Compartir, AudioFX, Loop, Temporizador, PiP, borrar búsquedas recientes, pegar enlace, Relacionados, Historial, calidades 720p/480p, "Descargar solo por Wi-Fi" y el diseño horizontal. Haz primero un inventario del código; lo que no tenga lugar en el mockup, pregúntalo.

## Flujo de trabajo
1. Inventaría pantallas y funciones actuales e indica el framework detectado. Lista lo que el mockup no cubre. Espera aprobación.
2. Crea un único archivo de tema con los tokens. Prohibido escribir colores sueltos en las pantallas.
3. Implementa UNA pantalla por vez.
4. Tras cada una, compila, toma captura, compárala con `pantallas.png`, enumera las diferencias, corrígelas y espera el visto bueno.
5. Nunca declares algo terminado sin haberlo compilado. Si no puedes capturar, dilo.
