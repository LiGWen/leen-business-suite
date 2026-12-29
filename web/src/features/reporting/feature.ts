import { ChartNoAxesCombined } from 'lucide-vue-next'
import type { Feature } from '../../shared/feature'
import { kinds } from '../../shared/domain'

export const reporting: Feature = {
  modules: [
    {
      key: 'bi',
      label: '经营分析',
      icon: ChartNoAxesCombined,
      show: Object.keys(kinds),
      cards: ['orders', 'stock', 'shipped'],
      create: 'ask',
      hint: '按可见数据汇总生产、质量与交付表现。选择单据编号可以检查来源。',
      empty: '从客户关系录入第一笔商机，或尝试经营问数。',
    },
  ],
  actions: {
    ask: {
      name: '经营问数',
      fields: { question: '问题，例如：当前合格率是多少？' },
      help: '默认使用本地指标。启用模型时会发送问题和汇总数字，请勿输入个人或商业秘密。',
    },
  },
}
