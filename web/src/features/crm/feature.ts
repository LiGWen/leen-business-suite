import { UsersRound } from 'lucide-vue-next'
import type { Feature } from '../../shared/feature'

export const crm: Feature = {
  modules: [
    {
      key: 'crm',
      label: '客户关系',
      icon: UsersRound,
      show: ['lead', 'order', 'contact'],
      cards: ['orders', 'ordered', 'shipped'],
      create: 'lead',
      hint: '记录客户意向与合同金额。成交后生成订单，进入生产排产。',
    },
  ],
  actions: {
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
    lose: {
      name: '标记流失',
      area: 'crm',
      kind: 'lead',
      status: '跟进中',
      help: '此商机将关闭，不生成订单。',
    },
  },
}
