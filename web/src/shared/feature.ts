import type { Component } from 'vue'
import type { Row, User } from './domain'
import type { RecordIndex } from './records'

export type Field = 'title' | 'detail' | 'qty' | 'amount' | 'question'
export type FormValues = Partial<Record<Field, string | number>>

export type Action = {
  name: string
  fields?: Partial<Record<Field, string>>
  help?: string
  // 行内动作需要模块、状态和单据类型。审批同时适用于费用和采购，不限定单一类型。
  area?: string
  status?: string
  kind?: string
  // 界面按当前快照判断是否可办；写入前服务端仍需在事务中锁单复核。
  visible?: (row: Row, index: RecordIndex, user: User) => boolean
  max?: (row: Row, index: RecordIndex) => number
}

/** 菜单定义归业务域维护，工作台只负责装配和排序。 */
export type Module = {
  key: string
  label: string
  icon: Component
  show: string[]
  cards: string[]
  hint: string
  create?: string
  empty?: string
  accepts?: (row: Row) => boolean
}
export type Feature = { modules: Module[]; actions: Record<string, Action> }
