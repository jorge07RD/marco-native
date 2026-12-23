// Día con el que se abrió la app desde el widget "Hoy y ayer" (ver
// SplashActivity.kt). Se pide una vez, antes de montar las rutas, para que la
// primera pantalla ya sea la de ese día y no la de hoy por un instante.

let fechaInicial = ''

export function cargarApertura(): Promise<void> {
  const db = typeof NativeModules !== 'undefined' ? NativeModules.NativeDatabaseModule : undefined
  if (!db?.tomarFechaInicial) return Promise.resolve()
  return new Promise((resolve) => {
    db.tomarFechaInicial((fecha: string) => {
      fechaInicial = fecha
      resolve()
    })
  })
}

export function rutaInicial(): string {
  return fechaInicial ? `/dashboard/${fechaInicial}` : '/dashboard'
}
