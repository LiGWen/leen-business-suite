import type { Row } from './domain'

export type RecordIndex = ReturnType<typeof indexRecords>

export const time = (iso: string) => new Date(iso).toLocaleString('zh-CN', { hour12: false })
export const number = (n: number) => n.toLocaleString('zh-CN')

// 统一处理展示单位，不把版本号、阈值和实际库存数量混为一谈。
export function quantity(r: Row) {
  if (r.kind === 'assembly') return number(r.qty) + ' 套/成品'
  if (r.kind === 'component') return number(r.qty) + ' 件/成品'
  if (r.kind === 'product') return 'V' + r.qty
  if (r.kind === 'device') return '上限 ' + number(r.qty)
  if (r.kind === 'line') return number(r.qty) + ' 件/天'
  if (r.kind === 'reading') return '读数 ' + number(r.qty)
  return r.qty ? number(r.qty) : r.amount ? '' : '—'
}

/** 建立一次索引，供整页的订单进度、待报工数、未结金额和追溯共同使用。 */
export function indexRecords(rows: Row[]) {
  const byId = new Map(rows.map((row) => [row.id, row]))
  const progress = new Map<number, { shipped: number; signed: number }>()
  const consumed = new Map<number, number>()
  const paidCents = new Map<number, number>()
  const processed = new Set<number>()
  for (const row of rows) {
    if (!row.parentId) continue
    const parentId = row.parentId
    if (row.kind === 'processing') processed.add(parentId)
    if (row.kind === 'batch' || row.kind === 'shipment') {
      consumed.set(parentId, (consumed.get(parentId) ?? 0) + row.qty)
    }
    // 显示余额以分计算，实际结算上限仍由后端加锁后重新核算。
    if (row.kind === 'payment' || row.kind === 'receipt') {
      paidCents.set(parentId, (paidCents.get(parentId) ?? 0) + Math.round(row.amount * 100))
    }
    if (row.kind !== 'shipment' && !(row.kind === 'freight' && row.status === '已签收')) continue
    let order = byId.get(parentId)
    while (order?.parentId && order.kind !== 'order') order = byId.get(order.parentId)
    if (order?.kind !== 'order') continue
    const total = progress.get(order.id) ?? { shipped: 0, signed: 0 }
    total[row.kind === 'shipment' ? 'shipped' : 'signed'] += row.qty
    progress.set(order.id, total)
  }
  return {
    progress,
    processed,
    find: (id: number | null) => (id === null ? undefined : byId.get(id)),
    remaining: (row: Row) => row.qty - (consumed.get(row.id) ?? 0),
    due: (row: Row) => (Math.round(row.amount * 100) - (paidCents.get(row.id) ?? 0)) / 100,
  }
}
