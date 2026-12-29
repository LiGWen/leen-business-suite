import {
  UsersRound,
  Factory,
  ScanLine,
  Warehouse,
  Wrench,
  ReceiptText,
  ContactRound,
  PackageOpen,
  PanelsTopLeft,
  ChartNoAxesCombined,
} from 'lucide-vue-next'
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
export type Snapshot = {
  records: Row[]
  metrics: Record<string, number>
  audit: { actor: string; action: string; recordId: number; at: string }[]
}
export type User = { username: string; role: string }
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
}
export const modules = [
  {
    key: 'crm',
    label: '客户关系',
    icon: UsersRound,
    show: ['lead', 'order'],
    create: 'lead',
    hint: '记录客户意向与合同金额。成交后生成订单，进入生产排产。',
  },
  {
    key: 'mes',
    label: '生产执行',
    icon: Factory,
    show: ['order', 'work', 'batch'],
    hint: '从待排产订单创建工单，开工后可分次报工。每次报工都生成独立检验批。',
  },
  {
    key: 'qms',
    label: '质量管理',
    icon: ScanLine,
    show: ['batch', 'lot', 'reject'],
    hint: '检查每个报工批次，按合格数量拆分。隔离品无法入库。',
  },
  {
    key: 'wms',
    label: '仓储管理',
    icon: Warehouse,
    show: ['lot', 'shipment'],
    hint: '确认合格批次入库，再按实际交付量分批发货。库存按已入库减已发货计算。',
  },
  {
    key: 'eam',
    label: '设备维护',
    icon: Wrench,
    show: ['repair'],
    create: 'repair',
    hint: '登记设备和故障现象，维修后填写处理结果并关闭报修单。',
  },
  {
    key: 'oa',
    label: '办公协同',
    icon: ReceiptText,
    show: ['expense'],
    create: 'apply',
    hint: '提交费用申请，由另一位经理或管理员在企业平台审批。',
  },
  {
    key: 'hrm',
    label: '人力资源',
    icon: ContactRound,
    show: ['employee'],
    create: 'hire',
    hint: '办理员工入职与离职留档。人事档案不会自动创建登录账号。',
  },
  {
    key: 'srm',
    label: '供应采购',
    icon: PackageOpen,
    show: ['purchase'],
    create: 'purchase',
    hint: '登记供应商和物料，交给经理审批。确认到货只更改采购单，不增加成品库存。',
  },
  {
    key: 'bip',
    label: '企业平台',
    icon: PanelsTopLeft,
    show: ['expense', 'purchase'],
    hint: '集中处理费用和采购审批，核对岗位权限与最近操作。申请人不能审批自己的单据。',
  },
  {
    key: 'bi',
    label: '经营分析',
    icon: ChartNoAxesCombined,
    show: Object.keys(kinds),
    create: 'ask',
    hint: '按可见数据汇总生产、质量与交付表现。选择单据编号可以检查来源。',
  },
]
export const metrics: Record<string, string> = {
  orders: '成交订单',
  ordered: '订购总量',
  produced: '累计报工',
  passed: '检验合格',
  rejected: '累计不合格',
  stock: '成品在库',
  shipped: '累计发货',
  openRepairs: '待维修',
  pending: '可见待审批',
}
export const cards: Record<string, string[]> = {
  crm: ['orders', 'ordered', 'shipped'],
  mes: ['ordered', 'produced', 'passed'],
  qms: ['produced', 'passed', 'rejected'],
  wms: ['passed', 'stock', 'shipped'],
  eam: ['openRepairs'],
  oa: ['pending'],
  srm: ['pending'],
  hrm: [],
  bip: ['pending', 'openRepairs', 'orders'],
  bi: ['orders', 'stock', 'shipped'],
}
export type Field = 'title' | 'detail' | 'qty' | 'amount' | 'question'
export type Action = {
  name: string
  role: string
  fields?: Partial<Record<Field, string>>
  kind?: string
  status?: string
  area?: string
  help?: string
}
export const actions: Record<string, Action> = {
  lead: {
    name: '新建商机',
    role: 'sales',
    fields: { title: '客户名称', detail: '产品名称', qty: '订购数量', amount: '合同总额（元）' },
  },
  win: {
    name: '确认成交',
    role: 'sales',
    area: 'crm',
    kind: 'lead',
    status: '跟进中',
    help: '将生成一笔待排产订单。',
  },
  lose: {
    name: '标记流失',
    role: 'sales',
    area: 'crm',
    kind: 'lead',
    status: '跟进中',
    help: '此商机将关闭，不生成订单。',
  },
  plan: { name: '排产', role: 'factory', area: 'mes', kind: 'order', status: '待排产' },
  start: { name: '开工', role: 'factory', area: 'mes', kind: 'work', status: '待开工' },
  report: {
    name: '报工',
    role: 'factory',
    area: 'mes',
    kind: 'work',
    status: '生产中',
    fields: { qty: '本次报工数量' },
  },
  inspect: {
    name: '提交检验',
    role: 'quality',
    area: 'qms',
    kind: 'batch',
    status: '待检',
    fields: { qty: '合格数量（可为 0）', detail: '不合格原因（全部合格可留空）' },
  },
  scrap: {
    name: '报废',
    role: 'quality',
    area: 'qms',
    kind: 'reject',
    status: '隔离中',
    help: '整批隔离品将报废，操作不可撤销。',
  },
  receive: { name: '入库', role: 'warehouse', area: 'wms', kind: 'lot', status: '待入库' },
  ship: {
    name: '分批发货',
    role: 'warehouse',
    area: 'wms',
    kind: 'lot',
    status: '已入库',
    fields: { qty: '本次出库数量' },
  },
  repair: { name: '设备报修', role: 'factory', fields: { title: '设备名称或编号', detail: '故障描述' } },
  fix: {
    name: '完成维修',
    role: 'factory',
    area: 'eam',
    kind: 'repair',
    status: '待维修',
    fields: { detail: '维修结果' },
  },
  apply: {
    name: '申请费用',
    role: 'staff',
    fields: { title: '事由', detail: '用途说明', amount: '申请金额（元）' },
  },
  hire: { name: '登记入职', role: 'office', fields: { title: '员工姓名', detail: '部门与岗位' } },
  leave: { name: '登记离职', role: 'office', area: 'hrm', kind: 'employee', status: '在职' },
  purchase: {
    name: '新建采购',
    role: 'office',
    fields: { title: '供应商名称', detail: '物料名称', qty: '采购数量', amount: '采购总额（元）' },
  },
  arrive: { name: '确认到货', role: 'office', area: 'srm', kind: 'purchase', status: '已通过' },
  approve: { name: '通过', role: 'manager', area: 'bip', status: '待审批', fields: { detail: '审批意见' } },
  deny: { name: '驳回', role: 'manager', area: 'bip', status: '待审批', fields: { detail: '驳回原因' } },
  ask: {
    name: '经营问数',
    role: 'all',
    fields: { question: '问题，例如：当前合格率是多少？' },
    help: '默认使用本地指标。启用模型时会发送问题和汇总数字，请勿输入个人或商业秘密。',
  },
}
export const empty: Record<string, string> = {
  mes: '请先在客户关系中成交一笔商机。',
  qms: '请先在生产执行中完成一次报工。',
  wms: '请先在质量管理中检验出合格品。',
  bip: '请先发起费用或采购申请。',
  bi: '从客户关系录入第一笔商机，或尝试经营问数。',
}
