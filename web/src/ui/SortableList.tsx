import {
  DndContext,
  KeyboardSensor,
  PointerSensor,
  closestCenter,
  useSensor,
  useSensors,
  type DragEndEvent,
  type Modifier,
} from '@dnd-kit/core'
import { SortableContext, arrayMove, sortableKeyboardCoordinates, useSortable, verticalListSortingStrategy } from '@dnd-kit/sortable'
import { CSS } from '@dnd-kit/utilities'
import { useEffect, useState, type ReactNode } from 'react'

const verticalOnly: Modifier = ({ transform }) => ({ ...transform, x: 0 })

export interface HandleProps {
  ref: (el: HTMLElement | null) => void
  [key: string]: unknown
}

/**
 * 손잡이를 끌어 순서를 바꾸는 목록.
 * 놓는 즉시 화면 순서를 바꾸고, 저장은 onReorder 에 맡긴다.
 */
export function SortableList<T>({
  items,
  getId,
  onReorder,
  renderItem,
}: {
  items: T[]
  getId: (item: T) => string
  onReorder: (ids: string[]) => void
  renderItem: (item: T, handle: HandleProps, dragging: boolean) => ReactNode
}) {
  const [order, setOrder] = useState<string[]>(() => items.map(getId))
  const key = items.map(getId).join(',')
  useEffect(() => setOrder(key ? key.split(',') : []), [key])
  const byId = new Map(items.map((i) => [getId(i), i]))
  const sensors = useSensors(
    useSensor(PointerSensor, { activationConstraint: { distance: 4 } }),
    useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates }),
  )
  const onDragEnd = (e: DragEndEvent) => {
    if (!e.over || e.active.id === e.over.id) return
    const next = arrayMove(order, order.indexOf(String(e.active.id)), order.indexOf(String(e.over.id)))
    setOrder(next)
    onReorder(next)
  }
  return (
    <DndContext sensors={sensors} collisionDetection={closestCenter} modifiers={[verticalOnly]} onDragEnd={onDragEnd}>
      <SortableContext items={order} strategy={verticalListSortingStrategy}>
        {order.map((id) => {
          const item = byId.get(id)
          return item ? <SortableRow key={id} id={id} render={(h, d) => renderItem(item, h, d)} /> : null
        })}
      </SortableContext>
    </DndContext>
  )
}

function SortableRow({ id, render }: { id: string; render: (h: HandleProps, dragging: boolean) => ReactNode }) {
  const { attributes, listeners, setNodeRef, setActivatorNodeRef, transform, transition, isDragging } = useSortable({ id })
  return (
    <div
      ref={setNodeRef}
      style={{ transform: CSS.Translate.toString(transform), transition, position: 'relative', zIndex: isDragging ? 3 : undefined }}
    >
      {render({ ref: setActivatorNodeRef, ...attributes, ...listeners }, isDragging)}
    </div>
  )
}
