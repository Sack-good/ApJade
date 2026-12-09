# Importaciones Jade · Ventas e inventario (demo)

App web instalable (PWA) para Windows y Android: ventas con boleta o factura (PDF formato SUNAT),
precio por unidad y por mayor, inventario en 2 tiendas y 2 almacenes, traslados, cambios de producto y usuarios.
Los datos viven en Firebase (plan gratuito Spark).

## Reglas de negocio que aplica la app

- **Precio por mayor**: desde 3 unidades **del mismo precio** (pueden ser modelos surtidos). Lo aplica la app sola, sin autorización.
- **Importados**: precio con IGV incluido; boleta o factura.
- **Nacionales**: sin IGV; **solo boleta electrónica**, nunca factura. Una venta con algún nacional solo puede ir con boleta.
- **Factura**: solo con RUC válido y dirección. **Boleta** desde S/ 700 exige DNI o RUC.
- **Series por tienda**: B001/F001 (Tienda 1), B002/F002 (Tienda 2), correlativo de 8 dígitos.
- **Pago al contado**: efectivo (con vuelto), Yape, transferencia o tarjeta (con n.° de operación).
- **Sin anulaciones ni devolución de dinero.** Cambio solo de peluches nacionales por otro nacional, con sustento;
  si el nuevo cuesta más, el cliente paga la diferencia.
- Roles: Administrador (todo), Encargado (productos e inventario), Vendedor (vende en su tienda).

> Demo: los comprobantes llevan la marca "SIN VALOR LEGAL" y no se envían a SUNAT. Para emitir de verdad
> hay que conectar un proveedor autorizado (OSE/PSE) en `src/sunat/emisor.ts`.

## 1. Crear el proyecto de Firebase (una sola vez)

1. Entra a <https://console.firebase.google.com> con una cuenta de Google y crea un proyecto (sin Analytics).
2. **Authentication** > Comenzar > habilita **Correo electrónico/contraseña**.
3. **Firestore Database** > Crear base de datos > ubicación `southamerica-east1` (o la más cercana) > modo producción.
4. **Configuración del proyecto** > Tus apps > **Web** (`</>`) > registra la app y copia los valores de `firebaseConfig`.
5. En esta carpeta copia `.env.example` como `.env.local` y pega esos valores.

## 2. Correr en tu PC

Necesitas Node.js 20 o superior.

```bash
cd web
npm install
npm run dev          # abre http://localhost:5173
```

El primer usuario que se registra con **"Primera vez"** configura la empresa (RUC, razón social, dirección) y queda como administrador.
Luego, en *Productos y precios*, puedes cargar el catálogo de ejemplo, y en *Usuarios* crear vendedores y encargados.

## 3. Publicar en internet (gratis, Firebase Hosting)

```bash
npx firebase login
npx firebase use --add          # elige tu proyecto
npm run build
npx firebase deploy --only hosting,firestore:rules
```

Te da una dirección `https://<proyecto>.web.app`. Las reglas de seguridad (`firestore.rules`) se publican en el mismo paso.

## 4. Instalar en los equipos

- **Windows**: abre la dirección en Edge o Chrome > icono "Instalar" en la barra de direcciones. Queda como app en el menú Inicio.
- **Android**: abre la dirección en Chrome > menú ⋮ > **Agregar a la pantalla principal** / **Instalar app**.

## Desarrollo y pruebas

```bash
npm test                     # reglas de negocio (vitest)
npm run emuladores           # Firebase local (necesita Java)
npm run dev:emulador         # app contra los emuladores
node pruebas/e2e.mjs         # recorrido completo con Playwright; capturas en pruebas/capturas/
```
