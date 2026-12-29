import type { Row, User } from './domain'
import type { RecordIndex } from './records'

export type Field = 'title' | 'detail' | 'qty' | 'amount' | 'question'
export type FormValues = Partial<Record<Field, string | number>>

type Action = {
  name: string
  fields?: Partial<Record<Field, string>>
  help?: string
  // 行内动作需要模块、状态和单据类型。审批同时适用于费用和采购，不限定单一类型。
  area?: string
  status?: string
  kind?: string
}

/** 这里只描述表单与操作入口，岗位授权来自服务端 AccessPolicy。 */
export const actions: Record<string, Action> = {
  // 商机与订单履约
  lead: {
    name: '新建商机',
    fields: { title: '客户名称', detail: '产品名称', qty: '订购数量', amount: '合同总额（元）' },
  },
  follow: {
    name: '记录跟进',
    area: 'crm',
    kind: 'lead',
    status: '跟进中',
    fields: { detail: '沟通内容与下一步' },
  },
  win: { name: '确认成交', area: 'crm', kind: 'lead', status: '跟进中', help: '将生成一笔待排产订单。' },
  lose: { name: '标记流失', area: 'crm', kind: 'lead', status: '跟进中', help: '此商机将关闭，不生成订单。' },
  dispatch: {
    name: '派车',
    area: 'tms',
    kind: 'shipment',
    status: '已发货',
    fields: { title: '承运商', detail: '运单编号' },
  },
  sign: {
    name: '确认签收',
    area: 'tms',
    kind: 'freight',
    status: '运输中',
    fields: { detail: '签收回执编号' },
  },
  closeOrder: {
    name: '确认结单',
    area: 'oms',
    kind: 'order',
    status: '已排产',
    help: '须全部签收。请先与经理核对加工费，结单后不能补登加工费，可登记收款。',
  },

  // 产品定义、原料与排程
  product: { name: '新建版本', fields: { title: '产品名称（与订单一致）', detail: '物料清单与工艺说明' } },
  component: {
    name: '添加用料',
    area: 'plm',
    kind: 'product',
    status: '草稿',
    fields: { title: '物料编码（例如 AX-01）', detail: '物料名称及规格', qty: '每件成品用量（正整数）' },
    help: '同一编码共用库存，请确保每个编码只代表一种规格。',
  },
  assembly: {
    name: '引用子件',
    area: 'plm',
    kind: 'product',
    status: '草稿',
    fields: { title: '已发布版本', qty: '每件所需子件数' },
    help: '子件须有用料清单，最多 8 层。系统合并同编码原料，不单独扣子件库存。',
  },
  publish: {
    name: '发布版本',
    area: 'plm',
    kind: 'product',
    status: '草稿',
    help: '将归档同名产品的原发布版本。',
  },
  buyMaterial: {
    name: '采购原料',
    area: 'mrp',
    kind: 'component',
    status: '已启用',
    fields: { title: '供应商', qty: '采购数量（件）', amount: '总金额（元）' },
    help: '请先核对在途采购，避免重复下单。采购审批通过后，到供应采购确认到货。',
  },
  receiveRaw: {
    name: '原料收料',
    area: 'wms',
    kind: 'raw',
    status: '待收料',
    help: '整批收料后才计入可用量，不增加成品库存。',
  },
  issue: {
    name: '工单领料',
    area: 'wms',
    kind: 'work',
    status: '待领料',
    help: '一次领用该工单的全部预留用料，完成后生产人员可开工。',
  },
  line: { name: '配置产线', fields: { title: '产线名称', detail: '车间与说明', qty: '日产能（件）' } },
  schedule: { name: '自动排程', area: 'aps', kind: 'order', status: '待排产' },

  // 生产、质检和成品库存
  plan: { name: '排产', area: 'mes', kind: 'order', status: '待排产' },
  start: { name: '开工', area: 'mes', kind: 'work', status: '待开工' },
  report: { name: '报工', area: 'mes', kind: 'work', status: '生产中', fields: { qty: '本次报工数量' } },
  inspect: {
    name: '提交检验',
    area: 'qms',
    kind: 'batch',
    status: '待检',
    fields: { qty: '合格数量（可为 0）', detail: '不合格原因（全部合格可留空）' },
  },
  scrap: {
    name: '报废',
    area: 'qms',
    kind: 'reject',
    status: '隔离中',
    help: '整批隔离品将报废，操作不可撤销。',
  },
  rework: {
    name: '转返工',
    area: 'qms',
    kind: 'reject',
    status: '隔离中',
    help: '复用本批隔离品，不再领新料。转返工后不可报废原隔离单，须重新开工、报工、检验。',
  },
  replace: {
    name: '发起补产',
    area: 'mes',
    kind: 'reject',
    status: '已报废',
    help: '按报废数量一次性生成补产工单。仍需开工、报工和重新检验。',
  },
  receive: { name: '入库', area: 'wms', kind: 'lot', status: '待入库' },
  ship: { name: '分批发货', area: 'wms', kind: 'lot', status: '已入库', fields: { qty: '本次出库数量' } },

  // 设备与采集
  repair: { name: '设备报修', fields: { title: '设备名称或编号', detail: '故障描述' } },
  fix: { name: '完成维修', area: 'eam', kind: 'repair', status: '待维修', fields: { detail: '维修结果' } },
  device: {
    name: '登记测点',
    fields: { title: '设备及测点名称', detail: '指标与单位', qty: '告警上限（正整数）' },
  },
  sample: {
    name: '上报读数',
    area: 'iot',
    kind: 'device',
    status: '监测中',
    fields: { qty: '当前读数（非负整数）' },
  },

  // 人事、费用和采购审批
  hire: { name: '登记入职', fields: { title: '员工姓名', detail: '部门与岗位' } },
  transfer: {
    name: '登记调岗',
    area: 'hrm',
    kind: 'employee',
    status: '在职',
    fields: { detail: '新部门与岗位' },
  },
  leave: { name: '登记离职', area: 'hrm', kind: 'employee', status: '在职' },
  apply: { name: '申请费用', fields: { title: '事由', detail: '用途说明', amount: '申请金额（元）' } },
  purchase: {
    name: '新建采购',
    fields: { title: '供应商名称', detail: '物料名称', qty: '采购数量', amount: '采购总额（元）' },
  },
  arrive: { name: '确认到货', area: 'srm', kind: 'purchase', status: '已通过' },
  policy: {
    name: '设置双审',
    fields: { amount: '双审门槛（元，含本数）', detail: '适用说明' },
    help: '替换当前规则。达到门槛的申请须由普通经办岗位提交。',
  },
  disable: { name: '停用规则', area: 'bpm', kind: 'policy', status: '生效中', help: '后续新申请恢复单审。' },
  approve: { name: '通过', area: 'bip', status: '待审批', fields: { detail: '审批意见' } },
  deny: { name: '驳回', area: 'bip', status: '待审批', fields: { detail: '驳回原因' } },
  firstPass: {
    name: '初审通过',
    area: 'bip',
    status: '待初审',
    fields: { detail: '初审意见（最多 140 字）' },
  },
  firstDeny: {
    name: '初审驳回',
    area: 'bip',
    status: '待初审',
    fields: { detail: '驳回原因（最多 140 字）' },
  },
  finalPass: {
    name: '复核通过',
    area: 'bip',
    status: '待复核',
    fields: { detail: '复核意见（最多 140 字）' },
  },
  finalDeny: {
    name: '复核驳回',
    area: 'bip',
    status: '待复核',
    fields: { detail: '驳回原因（最多 140 字）' },
  },

  // 结算与成本
  collect: {
    name: '登记收款',
    area: 'erp',
    kind: 'order',
    status: '已结单',
    fields: { amount: '本次收款（元）', detail: '回款凭据编号' },
  },
  pay: {
    name: '登记付款',
    area: 'erp',
    kind: 'purchase',
    status: '已到货',
    fields: { amount: '本次付款（元）', detail: '付款凭据编号' },
  },
  processing: {
    name: '登记加工费',
    area: 'fin',
    kind: 'work',
    status: '已完工',
    fields: { amount: '本工单加工费合计（元）', detail: '费用依据' },
    help: '每张工单仅可登记一次，提交后不能修改。按已发生未支付的加工费核算，不计入采购应付。',
  },

  // 经营问数与客服
  article: { name: '撰写知识', fields: { title: '主题或常见问题', detail: '答复（发布后组织内公开）' } },
  release: { name: '发布知识', area: 'ai', kind: 'article', status: '草稿' },
  archive: { name: '下架', area: 'ai', kind: 'article', status: '已发布' },
  support: {
    name: '知识问答',
    fields: { question: '问题或关键词' },
    help: '默认本地检索。开启客服模型后会外发问题及命中的已发布条目，请勿输入敏感信息。',
  },
  ticket: { name: '转人工', fields: { title: '工单主题', detail: '问题描述（请勿填写隐私信息）' } },
  reply: { name: '答复', area: 'ai', kind: 'ticket', status: '待解答', fields: { detail: '处理办法' } },
  ask: {
    name: '经营问数',
    fields: { question: '问题，例如：当前合格率是多少？' },
    help: '默认使用本地指标。启用模型时会发送问题和汇总数字，请勿输入个人或商业秘密。',
  },
}

/** 只显示当前单据还能执行的操作。展示时的余额可能过期，提交时由后端加锁复核。 */
export function rowActions(user: User, area: string, row: Row, index: RecordIndex) {
  return user.actions.filter((name) => {
    const action = actions[name]
    if (action?.area !== area || action.status !== row.status) return false
    if (action.kind && action.kind !== row.kind) return false
    if (area === 'bip' && user.username === row.owner) return false
    switch (name) {
      case 'collect':
      case 'pay':
        return index.due(row) > 0
      case 'processing':
        return index.find(row.parentId)?.status === '已排产' && !index.processed.has(row.id)
      case 'closeOrder':
        return index.progress.get(row.id)?.signed === row.qty
      default:
        return true
    }
  })
}
