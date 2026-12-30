import type { Action, Feature, Module } from '../shared/feature'
import type { Row, User } from '../shared/domain'
import type { RecordIndex } from '../shared/records'
import { crm } from '../features/crm/feature'
import { manufacturing } from '../features/manufacturing/feature'
import { operations } from '../features/operations/feature'
import { fulfillment } from '../features/fulfillment/feature'
import { finance } from '../features/finance/feature'
import { identity } from '../features/identity/feature'
import { reporting } from '../features/reporting/feature'
import { ai } from '../features/ai/feature'

// 默认落点只影响导航，不授予操作权限。
export const home: Record<string, string> = {
  factory: 'mes',
  warehouse: 'wms',
  quality: 'qms',
  manager: 'bip',
  office: 'srm',
  viewer: 'bi',
}
export const groups: Record<string, string> = {
  crm: '销售与制造',
  oa: '企业运营',
  oms: '履约与工程',
  iot: '连接与服务',
  bip: '管理与洞察',
}

// 菜单按操作习惯交错展示，业务规则仍由各域维护。
const order = [
  'crm',
  'mes',
  'qms',
  'wms',
  'eam',
  'oa',
  'hrm',
  'srm',
  'mrp',
  'erp',
  'fin',
  'oms',
  'tms',
  'plm',
  'aps',
  'iot',
  'bpm',
  'ai',
  'bip',
  'iam',
  'bi',
]
const features: Feature[] = [crm, manufacturing, operations, fulfillment, finance, identity, reporting, ai]
const screens = new Map<string, Module>()
export const actions: Record<string, Action> = Object.create(null)
for (const feature of features) {
  for (const screen of feature.modules) {
    if (screens.has(screen.key)) throw new Error('菜单重复：' + screen.key)
    screens.set(screen.key, screen)
  }
  for (const [name, action] of Object.entries(feature.actions)) {
    if (actions[name]) throw new Error('动作重复：' + name)
    actions[name] = action
  }
}
export const modules = order.map((key) => {
  const screen = screens.get(key)
  if (!screen || (screen.create && !actions[screen.create])) throw new Error('菜单配置缺失：' + key)
  return screen
})
if (new Set(order).size !== screens.size || modules.length !== screens.size) throw new Error('请核对菜单顺序')

/** 先按岗位过滤，再应用各业务域的单据状态与余额规则。 */
export function rowActions(user: User, area: string, row: Row, index: RecordIndex) {
  return user.actions.filter((name) => {
    const action = actions[name]
    if (action?.area !== area || action.status !== row.status) return false
    if (
      user.role !== 'admin' &&
      user.username !== row.owner &&
      ['follow', 'win', 'lose', 'transfer', 'leave', 'arrive', 'pay'].includes(name)
    )
      return false
    if (action.kind && action.kind !== row.kind) return false
    return action.visible?.(row, index, user) ?? true
  })
}
