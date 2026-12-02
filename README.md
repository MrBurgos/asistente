# Nova — compañera flotante con IA para Android

Mascota original que vive sobre tus apps, conversa contigo y, si se lo pides, usa el teléfono por ti
(abrir apps, tocar, escribir, desplazarse). Código propio; no usa arte, voces ni código de otros proyectos.

## Compilar sin computadora (GitHub Actions)
1. Crea un repositorio nuevo y privado en github.com.
2. Sube el contenido de esta carpeta (incluida la carpeta oculta `.github`). Lo más fácil: Codespaces
   (Code > Codespaces > Create), sube Nova.zip y en la terminal:
       unzip Nova.zip && cp -r Nova/. . && rm -rf Nova Nova.zip
       git add -A && git commit -m "Nova" && git push
3. Pestaña Actions > "Build APK" > cuando salga el check verde, descarga el artefacto "Nova-debug-apk".
4. Instala el APK. Nova usa otro identificador que PhoneAgent: se instala aparte, sin pisarlo.

## Actualizar
Sube el ZIP nuevo y ejecuta:
    unzip -o Nova.zip && cp -r Nova/. . && rm -rf Nova Nova.zip
    git add -A && git commit -m "actualizacion" && git push
El APK se firma con una llave fija (app/debug.keystore), así cada versión se instala encima de la anterior
sin desinstalar y sin perder tus ajustes.

## Primer uso
1. "Activar" Accesibilidad > Nova. Si el interruptor sale gris: Ajustes > Apps > Nova > menú ⋮ > "Permitir ajustes restringidos".
2. "Permitir" mostrar sobre otras apps.
3. En Cerebro elige Groq y pega tu API key.
4. "Mostrar mascota". Tócala para abrir el chat.

Si falla la compilación, copia las líneas que empiezan por `e:` del paso rojo de Actions.
