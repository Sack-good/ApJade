import { useState } from 'react'
import { HashRouter, Navigate, NavLink, Route, Routes, useLocation } from 'react-router-dom'
import { configurado } from './datos/firebase'
import { puedeAutorizar, ROLES } from './dominio/modelos'
import Cambio from './paginas/Cambio'
import Cambios from './paginas/Cambios'
import Comprobante from './paginas/Comprobante'
import Configuracion from './paginas/Configuracion'
import Existencias from './paginas/Existencias'
import Historial from './paginas/Historial'
import Inicio from './paginas/Inicio'
import Login from './paginas/Login'
import Movimientos from './paginas/Movimientos'
import Productos from './paginas/Productos'
import Usuarios from './paginas/Usuarios'
import Venta from './paginas/Venta'
import Ventas from './paginas/Ventas'
import { useSesion } from './sesion'
import { Avisos } from './ui/Aviso'
import { Cargando } from './ui/Componentes'
import { Icono } from './ui/Iconos'

export default function App() {
  return (
    <HashRouter>
      <Avisos />
      <Puerta />
    </HashRouter>
  )
}

/** Decide qué mostrar según el estado de la sesión. */
function Puerta() {
  const s = useSesion()
  if (!configurado) return <FaltaConfiguracion />
  switch (s.estado) {
    case 'CARGANDO': return <div className="pantalla-centro"><Cargando /></div>
    case 'SIN_SESION': return <Login />
    case 'SIN_EMPRESA': return <Configuracion inicial />
    case 'NO_HABILITADO': return <Login noHabilitado={s.cuenta?.email ?? ''} />
    case 'ERROR': return <Login errorCarga={s.error} />
    case 'LISTO': return <Marco />
  }
}

function FaltaConfiguracion() {
  return (
    <div className="pantalla-centro">
      <div className="tarjeta" style={{ maxWidth: 520 }}>
        <h1>Falta conectar Firebase</h1>
        <p>Copia el archivo <code>.env.example</code> como <code>.env.local</code> y completa los datos de tu proyecto
          de Firebase (ver <code>web/README.md</code>).</p>
      </div>
    </div>
  )
}

/** Quién ve cada opción: todos, encargado (y admin) o solo admin. */
const menu: { ruta: string; icono: string; texto: string; nivel?: 'ENCARGADO' | 'ADMIN' }[] = [
  { ruta: '/', icono: 'inicio', texto: 'Inicio' },
  { ruta: '/venta', icono: 'venta', texto: 'Nueva venta' },
  { ruta: '/ventas', icono: 'comprobante', texto: 'Comprobantes' },
  { ruta: '/productos', icono: 'producto', texto: 'Productos y precios' },
  { ruta: '/existencias', icono: 'existencias', texto: 'Existencias' },
  { ruta: '/movimientos', icono: 'movimientos', texto: 'Entradas, salidas y traslados', nivel: 'ENCARGADO' },
  { ruta: '/historial', icono: 'historial', texto: 'Historial', nivel: 'ENCARGADO' },
  { ruta: '/cambios', icono: 'cambio', texto: 'Cambios de producto' },
  { ruta: '/usuarios', icono: 'usuarios', texto: 'Usuarios', nivel: 'ADMIN' },
  { ruta: '/empresa', icono: 'empresa', texto: 'Datos de la empresa', nivel: 'ADMIN' }
]

/** Estructura de la app: menú lateral (en celular se abre con el botón ☰) y contenido. */
function Marco() {
  const s = useSesion()
  const [abierto, setAbierto] = useState(false)
  const { pathname } = useLocation()
  const usuario = s.usuario!
  const esAdmin = usuario.rol === 'ADMIN'
  const esEncargado = puedeAutorizar(usuario.rol)
  const permitido = (n?: 'ENCARGADO' | 'ADMIN') => !n || (n === 'ADMIN' ? esAdmin : esEncargado)
  const titulo = menu.find(m => m.ruta === pathname)?.texto ?? 'Importaciones Jade'

  return (
    <div className={`marco ${abierto ? 'menu-abierto' : ''}`}>
      {abierto && <div className="velo" aria-hidden="true" onClick={() => setAbierto(false)} />}
      <aside className="lateral" onClick={() => setAbierto(false)}>
        <div className="marca">
          <span className="logo"><Icono nombre="producto" tam={26} /></span>
          <div>
            <strong>{s.empresa?.nombreComercial || 'Importaciones Jade'}</strong>
            <small>Ventas e inventario</small>
          </div>
        </div>
        <nav>
          {menu.filter(m => permitido(m.nivel)).map(m => (
            <NavLink key={m.ruta} to={m.ruta} end={m.ruta === '/'}>
              <Icono nombre={m.icono} /> {m.texto}
            </NavLink>
          ))}
        </nav>
        <div className="perfil">
          <div><strong>{usuario.nombre}</strong><small>{ROLES[usuario.rol]}</small></div>
          <button className="boton-icono" title="Cerrar sesión" aria-label="Cerrar sesión"
            onClick={() => { if (confirm('¿Cerrar sesión?')) void s.salir() }}>
            <Icono nombre="salir" />
          </button>
        </div>
      </aside>
      <div className="contenido">
        <header className="barra">
          <button className="boton-icono solo-movil" aria-label="Abrir menú" onClick={() => setAbierto(a => !a)}>☰</button>
          <h1>{titulo}</h1>
          <SelectorLocal />
        </header>
        <main>
          <Routes>
            <Route path="/" element={<Inicio />} />
            <Route path="/venta" element={<Venta />} />
            <Route path="/ventas" element={<Ventas />} />
            <Route path="/comprobante/:id" element={<Comprobante />} />
            <Route path="/cambio/:id" element={<Cambio />} />
            <Route path="/productos" element={<Productos />} />
            <Route path="/existencias" element={<Existencias />} />
            {esEncargado && <Route path="/movimientos" element={<Movimientos />} />}
            {esEncargado && <Route path="/historial" element={<Historial />} />}
            <Route path="/cambios" element={<Cambios />} />
            {esAdmin && <Route path="/usuarios" element={<Usuarios />} />}
            {esAdmin && <Route path="/empresa" element={<Configuracion />} />}
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </main>
      </div>
    </div>
  )
}

/** Local donde se está trabajando. Encargados y administrador pueden cambiarlo. */
function SelectorLocal() {
  const s = useSesion()
  const local = s.local!
  if (!puedeAutorizar(s.usuario!.rol)) {
    return <span className="chip-local"><Icono nombre="tienda" tam={18} /> {local.nombre}</span>
  }
  return (
    <label className="chip-local">
      <Icono nombre="tienda" tam={18} />
      <select aria-label="Local de trabajo" value={local.id} onChange={e => s.cambiarLocal(e.target.value)}>
        {s.locales.map(l => <option key={l.id} value={l.id}>{l.nombre}</option>)}
      </select>
    </label>
  )
}
