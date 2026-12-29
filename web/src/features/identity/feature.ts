import { UsersRound } from 'lucide-vue-next'
import type { Feature } from '../../shared/feature'

export const identity: Feature = {
  modules: [
    {
      key: 'iam',
      label: '组织与权限',
      icon: UsersRound,
      show: [],
      cards: [],
      hint: '建立部门、分配个人岗位并查看登录记录。调岗或停用后，原有会话将于下次请求时失效。',
    },
  ],
  actions: {},
}
