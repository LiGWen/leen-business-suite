/** 与服务端 Row 对应，parentId 指向来源单据，owner 是经办账号而非岗位。 */
export type Row = {
  id: number
  kind: string
  title: string
  detail: string
  qty: number
  amount: number
  status: string
  owner: string
  parentId: number | null
  createdAt: string
}

export type Finance = {
  receivable: number
  payable: number
  cashChange: number
  rawValue: number
  orders: {
    id: number
    contract: number
    material: number
    processing: number
    total: number
    // 未结单或未记录成本时不估算毛利，不能按 0 元展示。
    gross: number | null
    collected: number
  }[]
  entries: { source: number; memo: string; debit: string; credit: string; amount: number }[]
  accounts: { name: string; debit: number; credit: number }[]
}

/** 同一次工作台查询得到的可见数据；无财务权限时 finance 为 null。 */
export type Snapshot = {
  rowActions?: Record<number, string[]> | null
  finance: Finance | null
  materials: {
    code: string
    demand: number
    onHand: number
    reserved: number
    available: number
    shortage: number
  }[]
  records: Row[]
  metrics: Record<string, number>
  audit: { actor: string; action: string; recordId: number; at: string }[]
}

export type Navigation = {
  moduleKey: string
  label: string
  category: string
  routePath: string
  positionNo: number
  version: number
}
export type Preferences = {
  title: string
  notice: string
  expenseLimit: number
  dictionaries: Record<string, Record<string, string>>
}
export type User = {
  username: string
  role: string
  roleCodes: string[]
  customAccess: boolean
  navigation: Navigation[]
  department: string | null
  actions: string[]
  modules: string[]
  ledgers: string[]
}

export const roles: Record<string, string> = {
  admin: '系统管理',
  sales: '销售',
  factory: '生产',
  quality: '质检',
  warehouse: '仓储',
  office: '行政采购',
  manager: '经理',
  viewer: '只读访客',
}

// 个人账号按原名显示；只对八个内置账号使用岗位中文名。
export function operatorName(username: string) {
  return Object.hasOwn(roles, username) ? roles[username] : username
}

export const kinds: Record<string, string> = {
  lead: '商机',
  order: '订单',
  work: '工单',
  batch: '检验批',
  lot: '合格批',
  reject: '隔离单',
  shipment: '发货单',
  repair: '报修单',
  expense: '费用单',
  employee: '人员档案',
  purchase: '采购单',
  contact: '跟进记录',
  transfer: '调岗记录',
  product: '产品版本',
  line: '产线',
  freight: '运单',
  device: '测点',
  reading: '采样',
  policy: '流程规则',
  receipt: '收款单',
  payment: '付款单',
  article: '知识条目',
  ticket: '客服工单',
  assembly: '子件引用',
  processing: '加工费',
  component: '用料明细',
  raw: '原料批',
  allocation: '领料明细',
}
