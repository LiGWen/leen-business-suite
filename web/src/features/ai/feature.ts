import { MessagesSquare } from 'lucide-vue-next'
import type { Feature } from '../../shared/feature'

export const ai: Feature = {
  modules: [
    {
      key: 'ai',
      label: '知识与客服',
      icon: MessagesSquare,
      show: ['article', 'ticket'],
      cards: ['articles', 'tickets'],
      create: 'support',
      hint: '按关键词从已发布知识中查找答案，核对来源。未解决时提交人工工单，由销售答复。',
      empty: '由经理发布知识条目，或点击转人工提交问题。',
    },
  ],
  actions: {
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
  },
}
