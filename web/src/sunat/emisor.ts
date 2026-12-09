import type { Empresa, Venta } from '../dominio/modelos'

/**
 * Punto de conexión con SUNAT.
 *
 * Para que un comprobante tenga validez tributaria se envía a SUNAT por medio de un proveedor
 * autorizado (OSE/PSE, por ejemplo Nubefact), que pide el certificado digital del RUC y cobra
 * una mensualidad. En la DEMO se usa `emisorDemo`, que no envía nada: el comprobante queda
 * "NO_ENVIADO" y el PDF dice "SIN VALOR LEGAL".
 *
 * Cuando la empresa contrate el proveedor, se escribe otro emisor que llame a su API
 * (Nubefact recibe un JSON con los mismos datos de `Venta`) y se usa en lugar de emisorDemo.
 * Por seguridad, esa llamada debe hacerse desde un servidor (Cloud Functions), no desde el navegador.
 */
export interface ResultadoEnvio {
  aceptado: boolean
  estado: string
  mensaje: string
  /** Código hash/resumen que devuelve SUNAT para imprimir en el comprobante. */
  resumen?: string
}

export interface EmisorElectronico {
  enviar(empresa: Empresa, venta: Venta): Promise<ResultadoEnvio>
}

export const emisorDemo: EmisorElectronico = {
  async enviar() {
    return { aceptado: false, estado: 'NO_ENVIADO', mensaje: 'Versión demo: el comprobante no se envía a SUNAT' }
  }
}

export const emisorActual: EmisorElectronico = emisorDemo
