import { ReceiptText, ContactRound, PackageOpen, Workflow, PanelsTopLeft } from 'lucide-vue-next'
import type { Feature } from '../../shared/feature'
import type { Action } from '../../shared/feature'

// 审批看真实经办人，不能因调岗而允许自审。
const otherApplicant: Action['visible'] = (row, _index, user) => user.username !== row.owner

export const operations: Feature = {
  modules: [
    {
      key: 'oa',
      label: '办公协同',
      icon: ReceiptText,
      show: ['expense'],
      cards: ['pending'],
      create: 'apply',
      hint: '提交费用申请，由另一位经理或管理员在企业平台审批。',
    },
    {
      key: 'hrm',
      label: '人力资源',
      icon: ContactRound,
      show: ['employee', 'transfer'],
      cards: [],
      create: 'hire',
      hint: '办理员工入职与离职留档。人事档案不会自动创建登录账号。',
    },
    {
      key: 'srm',
      label: '供应采购',
      icon: PackageOpen,
      show: ['purchase'],
      cards: ['pending'],
      create: 'purchase',
      hint: '登记供应商和物料，交给经理审批。确认到货只更改采购单，不增加成品库存。',
    },
    {
      key: 'bpm',
      label: '流程管理',
      icon: Workflow,
      show: ['policy', 'expense', 'purchase'],
      cards: ['pending', 'review'],
      create: 'policy',
      hint: '达到门槛的新申请须经理初审、管理员复核；其余走单审。更改规则不改变在途单据。审批请到企业平台。',
      empty: '管理员可设置双审门槛，未设置时走单审。',
    },
    {
      key: 'bip',
      label: '企业平台',
      icon: PanelsTopLeft,
      show: ['expense', 'purchase'],
      cards: ['pending', 'openRepairs', 'orders'],
      hint: '集中处理费用和采购审批，核对岗位权限与最近操作。申请人不能审批自己的单据。',
      empty: '请先发起费用或采购申请。',
    },
  ],
  actions: {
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
    disable: {
      name: '停用规则',
      area: 'bpm',
      kind: 'policy',
      status: '生效中',
      help: '后续新申请恢复单审。',
    },
    approve: {
      visible: otherApplicant,
      name: '通过',
      area: 'bip',
      status: '待审批',
      fields: { detail: '审批意见' },
    },
    deny: {
      visible: otherApplicant,
      name: '驳回',
      area: 'bip',
      status: '待审批',
      fields: { detail: '驳回原因' },
    },
    firstPass: {
      visible: otherApplicant,
      name: '初审通过',
      area: 'bip',
      status: '待初审',
      fields: { detail: '初审意见（最多 140 字）' },
    },
    firstDeny: {
      visible: otherApplicant,
      name: '初审驳回',
      area: 'bip',
      status: '待初审',
      fields: { detail: '驳回原因（最多 140 字）' },
    },
    finalPass: {
      visible: otherApplicant,
      name: '复核通过',
      area: 'bip',
      status: '待复核',
      fields: { detail: '复核意见（最多 140 字）' },
    },
    finalDeny: {
      visible: otherApplicant,
      name: '复核驳回',
      area: 'bip',
      status: '待复核',
      fields: { detail: '驳回原因（最多 140 字）' },
    },
  },
}
