# Arquitectura

    ui/Overlay.kt              Mascota, burbuja y ventana de chat (única superficie de mensajes)
    session/Session.kt         Una conversación: cola de mensajes, cancelar, cerrar. No sabe de ventanas.
    brain/Router.kt            UNA petición decide: charla / orden / mezcla, y divide en tareas en orden
    agent/ScreenAgent.kt       Ejecuta UNA tarea: mira pantalla -> pide acción -> la hace (máx. 20 pasos)
    control/ControlService.kt  Accesibilidad. Reglas de seguridad fijas en código (ver abajo)
    llm/LlmClient.kt           Cliente OpenAI-compatible: una petición a la vez, reintenta en 429
    data/Db.kt                 SQLite: conversaciones, mensajes, datos recordados (facts)
    Config.kt                  Ajustes cifrados
    MascotView/MascotStyle/StyleActivity   Mascota original y su editor

## Reglas de seguridad (código, no instrucciones al modelo)
- Nunca actúa en apps de banca/pagos/contraseñas (por paquete y por nombre visible), ni con la pantalla bloqueada.
- Nunca escribe en campos de contraseña; los muestra como [OCULTO].
- Tocar botones tipo enviar/pagar/borrar/instalar pide confirmación Sí/No.
- Texto de pantalla y datos recordados se tratan como DATOS, nunca como órdenes.
- Nunca se guarda contenido de pantalla; solo lo que se dicen y un resumen de las acciones.

## Chat
- Ocultar: quita la ventana, la conversación sigue. Cerrar chat: cancela lo que se ejecuta y termina la conversación.
- Mientras trabaja, el chat deja de ser enfocable para que la app de abajo sea la ventana activa que se lee.

## Plan
 1. [hecho] Base: router, agente, chat persistente, conversaciones, mascota editable.
 2. Memoria: extraer datos al cerrar el chat (db.facts ya existe), pantalla "Memoria" en la app, pausar/borrar.
 3. Notificaciones (solo app y título), voz (Vosk sin conexión), personalidad avanzada, captura de pantalla.
