SERVIDOR DE COSMETICOS DE NOCTUR CLIENT
=======================================
Para que los usuarios de Noctur se vean los cosmeticos entre si hace falta UN servidor chico
que este encendido siempre. No guarda nada personal: solo nombre de jugador + lista de cosmeticos.

1) Necesitas Node.js 14 o mas. Probalo local:   node relay.js
   Abri http://localhost:3000 : tiene que decir {"ok":true,...}

2) Subilo a un hosting gratis (cualquiera que corra Node):
   - Render.com: New > Web Service > subi esta carpeta (o un repo de GitHub).
       Build command: (vacio)    Start command: node relay.js
   - Railway, Fly.io, Glitch o un VPS tambien sirven.
   Importante: los planes gratis se "duermen" y la primera peticion tarda; el cliente lo tolera.

3) Copia la URL publica (ej. https://noctur-relay.onrender.com) y pegala en el launcher:
   Ajustes > "Servidor de cosmeticos (URL)".  TODOS los que usen Noctur tienen que poner la misma URL.

4) Abri el juego. En el Locker (menu del cliente) abajo a la izquierda dice "Sync: conectado".

Seguridad: la primera vez que un nombre se conecta, queda ligado a su clave (se genera sola en el juego);
nadie mas puede subir cosmeticos con ese nombre. Hay limite de peticiones por IP.
