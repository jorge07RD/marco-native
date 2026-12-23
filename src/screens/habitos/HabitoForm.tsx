import { useCallback, useState } from '@lynx-js/react'

import { createHabito, updateHabito } from '../../api/marco'
import type { Categoria, Habito, HabitoCreate } from '../../api/types'
import { ColorPicker } from '../../components/ColorPicker'
import { HoraPickerSheet } from '../../components/HoraPickerSheet'
import { Switch } from '../../components/Switch'
import { useModalHost } from '../../components/useModalHost'
import { INPUT_TEXT_COLOR } from '../../lib/colors'
import { formatNumero } from '../../lib/formato'
import { TOMA_DESDE, TOMA_HASTA, describirTomas, horarioValido, parseCantidad, tomaPorDefecto } from '../../lib/tomas'
import './HabitoForm.css'

const DIAS_SEMANA: { letra: string; label: string }[] = [
  { letra: 'L', label: 'L' },
  { letra: 'M', label: 'M' },
  { letra: 'X', label: 'X' },
  { letra: 'J', label: 'J' },
  { letra: 'V', label: 'V' },
  { letra: 'S', label: 'S' },
  { letra: 'D', label: 'D' },
]

// Paleta exacta del original (marco/frontend HabitoForm.svelte).
const COLORES = ['#e94560', '#00ff88', '#7b2cbf', '#0b61b8', '#ffd60a', '#ff6b35', '#4ecdc4', '#533483']

function parseDias(dias: string): string[] {
  try {
    const parsed: unknown = JSON.parse(dias)
    return Array.isArray(parsed) ? parsed.filter((d): d is string => typeof d === 'string') : []
  } catch {
    return []
  }
}

interface HabitoFormProps {
  categorias: Categoria[]
  initial: Habito | null
  onCancel: () => void
  onSaved: () => void
}

export function HabitoForm({ categorias, initial, onCancel, onSaved }: HabitoFormProps) {
  const [nombre, setNombre] = useState(initial?.nombre ?? '')
  const [descripcion, setDescripcion] = useState(initial?.descripcion ?? '')
  const [categoriaId, setCategoriaId] = useState<number | null>(initial?.categoria_id ?? categorias[0]?.id ?? null)
  const [unidadMedida, setUnidadMedida] = useState(initial?.unidad_medida ?? '')
  const [metaDiaria, setMetaDiaria] = useState(initial ? String(initial.meta_diaria) : '')
  const [dias, setDias] = useState<string[]>(initial ? parseDias(initial.dias) : ['L', 'M', 'X', 'J', 'V', 'S', 'D'])
  const [color, setColor] = useState(initial?.color ?? COLORES[0])
  const [activo, setActivo] = useState(initial ? initial.activo !== 0 : true)
  const [oculto, setOculto] = useState(initial ? initial.oculto === 1 : false)
  const [marcadoPorDefecto, setMarcadoPorDefecto] = useState(initial ? initial.marcado_por_defecto === 1 : false)
  const [tomaUnidad, setTomaUnidad] = useState(initial?.toma_unidad ?? '')
  const [tomaCantidad, setTomaCantidad] = useState(
    initial?.toma_cantidad ? formatNumero(initial.toma_cantidad, 4) : '',
  )
  const [tomaDesde, setTomaDesde] = useState(initial?.toma_desde ?? TOMA_DESDE)
  const [tomaHasta, setTomaHasta] = useState(initial?.toma_hasta ?? TOMA_HASTA)
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)

  const toggleDia = useCallback((letra: string) => {
    setDias((prev) => (prev.includes(letra) ? prev.filter((d) => d !== letra) : [...prev, letra]))
  }, [])

  const modalHost = useModalHost()
  const elegirHora = (titulo: string, actual: string, guardar: (hora: string) => void) => {
    modalHost.open(
      <HoraPickerSheet
        inicial={actual}
        existentes={[]}
        titulo={titulo}
        accion="Elegir"
        onCancel={modalHost.close}
        onAdd={(hora) => {
          modalHost.close()
          guardar(hora)
        }}
      />,
    )
  }

  // Lo que hará el widget con lo escrito hasta ahora. En blanco se usan los
  // valores por defecto, que también son el placeholder de cada campo.
  const metaActual = parseCantidad(metaDiaria)
  const porDefecto = tomaPorDefecto(unidadMedida, metaActual ?? 1)
  const resumenTomas =
    metaActual && unidadMedida.trim() && horarioValido(tomaDesde, tomaHasta)
      ? describirTomas(
          metaActual,
          unidadMedida.trim(),
          tomaUnidad.trim() || porDefecto.unidad,
          parseCantidad(tomaCantidad) ?? porDefecto.cantidad,
          tomaDesde,
          tomaHasta,
        )
      : null

  // Nota: el <input> de esta app NO es el de Lynx, es el componente propio
  // LynxInputComponent.kt del shell Android, y ahí `value` está expuesto como
  // @LynxProp — o sea que se precarga y se controla por prop, como en React.
  // (Antes esto se hacía con `invoke({method:'setValue'})` por SelectorQuery,
  // pero ese método no existe: el único @LynxUIMethod del componente es
  // `focus`, así que el invoke fallaba en silencio con METHOD_NOT_FOUND y los
  // campos salían vacíos al editar.)

  const handleSubmit = useCallback(() => {
    const metaNum = Number(metaDiaria)
    if (!nombre.trim() || !unidadMedida.trim() || !categoriaId || dias.length === 0 || !metaNum || metaNum <= 0) {
      setError('Completa nombre, unidad, meta diaria (> 0), categoría y al menos un día.')
      return
    }
    if (tomaCantidad.trim() && parseCantidad(tomaCantidad) === null) {
      setError('La cantidad de cada toma tiene que ser un número mayor que 0.')
      return
    }
    if (!horarioValido(tomaDesde, tomaHasta)) {
      setError('El horario de las tomas tiene que terminar después de empezar.')
      return
    }
    setError(null)
    setSaving(true)

    const payload: HabitoCreate = {
      nombre: nombre.trim(),
      descripcion: descripcion.trim() || null,
      categoria_id: categoriaId,
      unidad_medida: unidadMedida.trim(),
      meta_diaria: metaNum,
      dias: JSON.stringify(dias),
      color,
      activo: activo ? 1 : 0,
      oculto: oculto ? 1 : 0,
      marcado_por_defecto: marcadoPorDefecto ? 1 : 0,
      toma_unidad: tomaUnidad.trim() || null,
      toma_cantidad: parseCantidad(tomaCantidad),
      toma_desde: tomaDesde,
      toma_hasta: tomaHasta,
    }

    const request = initial ? updateHabito(initial.id, payload) : createHabito(payload)
    request
      .then(() => onSaved())
      .catch(() => setError('No se pudo guardar el hábito.'))
      .finally(() => setSaving(false))
  }, [
    nombre,
    descripcion,
    categoriaId,
    unidadMedida,
    metaDiaria,
    dias,
    color,
    activo,
    oculto,
    marcadoPorDefecto,
    tomaUnidad,
    tomaCantidad,
    tomaDesde,
    tomaHasta,
    initial,
    onSaved,
  ])

  return (
    <view className="HabitoForm">
      <text className="HabitoFormTitle">{initial ? 'Editar hábito' : 'Nuevo hábito'}</text>

      <text className="HabitoFormLabel">Nombre</text>
      <input
        text-color={INPUT_TEXT_COLOR}
        id="habito-form-nombre"
        className="HabitoFormInput"
        value={nombre}
        bindinput={(e) => setNombre(e.detail.value)}
      />

      <text className="HabitoFormLabel">Descripción (opcional)</text>
      <input
        text-color={INPUT_TEXT_COLOR}
        id="habito-form-descripcion"
        className="HabitoFormInput"
        value={descripcion}
        bindinput={(e) => setDescripcion(e.detail.value)}
      />

      <text className="HabitoFormLabel">Categoría</text>
      <view className="ChipRow">
        {categorias.map((cat) => (
          <view
            key={cat.id}
            className={`Chip ${categoriaId === cat.id ? 'Chip--active' : ''}`}
            bindtap={() => setCategoriaId(cat.id)}
          >
            <text className={`ChipText ${categoriaId === cat.id ? 'ChipText--active' : ''}`}>{cat.nombre}</text>
          </view>
        ))}
      </view>

      <text className="HabitoFormLabel">Unidad de medida</text>
      <input
        text-color={INPUT_TEXT_COLOR}
        id="habito-form-unidad"
        className="HabitoFormInput"
        value={unidadMedida}
        placeholder="veces, minutos, vasos…"
        bindinput={(e) => setUnidadMedida(e.detail.value)}
      />

      <text className="HabitoFormLabel">Meta diaria</text>
      <input
        text-color={INPUT_TEXT_COLOR}
        id="habito-form-meta"
        className="HabitoFormInput"
        value={metaDiaria}
        type="number"
        bindinput={(e) => setMetaDiaria(e.detail.value)}
      />

      <text className="HabitoFormLabel">Días</text>
      <view className="ChipRow">
        {DIAS_SEMANA.map((d) => (
          <view
            key={d.letra}
            className={`DayChip ${dias.includes(d.letra) ? 'DayChip--active' : ''}`}
            bindtap={() => toggleDia(d.letra)}
          >
            <text className={`ChipText ${dias.includes(d.letra) ? 'ChipText--active' : ''}`}>{d.label}</text>
          </view>
        ))}
      </view>

      <text className="HabitoFormLabel">Color</text>
      <view className="ChipRow">
        {COLORES.map((c) => (
          <view
            key={c}
            className={`ColorSwatch ${color === c ? 'ColorSwatch--active' : ''}`}
            style={{ backgroundColor: c }}
            bindtap={() => setColor(c)}
          />
        ))}
      </view>
      <ColorPicker value={color} onChange={setColor} />

      <view className="ActivoRow" bindtap={() => setActivo((a) => !a)}>
        <text className="HabitoFormLabel">Activo</text>
        <Switch on={activo} />
      </view>

      <view className="ActivoRow" bindtap={() => setOculto((o) => !o)}>
        <text className="HabitoFormLabel">Ocultar hábito</text>
        <Switch on={oculto} />
      </view>

      <view className="ActivoRow" bindtap={() => setMarcadoPorDefecto((m) => !m)}>
        <text className="HabitoFormLabel">Marcado por defecto</text>
        <Switch on={marcadoPorDefecto} />
      </view>

      <text className="HabitoFormSeccion">Widget de tomas</text>
      <text className="HabitoFormAyuda">
        Reparte la meta en partes iguales y súmalas con un toque desde la pantalla de inicio.
      </text>

      <text className="HabitoFormLabel">Nombre de cada toma</text>
      <input
        text-color={INPUT_TEXT_COLOR}
        id="habito-form-toma-unidad"
        className="HabitoFormInput"
        value={tomaUnidad}
        placeholder={porDefecto.unidad}
        bindinput={(e) => setTomaUnidad(e.detail.value)}
      />

      <text className="HabitoFormLabel">
        {unidadMedida.trim() ? `Cantidad por toma (${unidadMedida.trim()})` : 'Cantidad por toma'}
      </text>
      <input
        text-color={INPUT_TEXT_COLOR}
        id="habito-form-toma-cantidad"
        className="HabitoFormInput"
        value={tomaCantidad}
        placeholder={formatNumero(porDefecto.cantidad)}
        bindinput={(e) => setTomaCantidad(e.detail.value)}
      />

      <view className="ActivoRow" bindtap={() => elegirHora('Primera hora', tomaDesde, setTomaDesde)}>
        <text className="HabitoFormLabel">Desde</text>
        <text className="HabitoFormHora">{tomaDesde}</text>
      </view>
      <view className="ActivoRow" bindtap={() => elegirHora('Última hora', tomaHasta, setTomaHasta)}>
        <text className="HabitoFormLabel">Hasta</text>
        <text className="HabitoFormHora">{tomaHasta}</text>
      </view>
      {resumenTomas ? <text className="HabitoFormAyuda">{resumenTomas}</text> : null}

      {error ? <text className="HabitoFormError">{error}</text> : null}

      <view className="FormButtonRow">
        <view className="FormButton FormButton--secondary" bindtap={onCancel}>
          <text className="FormButtonText">Cancelar</text>
        </view>
        <view className="FormButton" bindtap={handleSubmit}>
          <text className="FormButtonText">{saving ? 'Guardando…' : 'Guardar'}</text>
        </view>
      </view>
    </view>
  )
}
