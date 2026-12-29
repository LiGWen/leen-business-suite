<script setup lang="ts">
import { ref } from 'vue'
import { ArrowRight, Layers3 } from 'lucide-vue-next'
import { roles } from '../../shared/domain'

defineProps<{ busy: boolean; error: string }>()
const emit = defineEmits<{ login: [username: string, password: string] }>()
const username = ref('admin')
const password = ref('')
function submit() {
  emit('login', username.value, password.value)
  password.value = ''
}
</script>
<template>
  <div class="login">
    <section>
      <div class="brand">
        <Layers3 />
        Leen 智造
      </div>
      <small>OPERATIONS SUITE</small>
      <h1>
        从第一笔订单，
        <br />
        到最后一次交付。
      </h1>
      <p>客户 · 生产 · 质量 · 仓储 · 经营分析</p>
    </section>
    <form @submit.prevent="submit">
      <h2>登录工作台</h2>
      <p>输入个人账号，或选择内置岗位账号。</p>
      <label>
        账号
        <input name="username" autocomplete="username" required v-model.trim="username" list="accounts" />
      </label>
      <datalist id="accounts">
        <option v-for="(label, id) in roles" :key="id" :value="id">{{ label }}</option>
      </datalist>
      <label>
        密码
        <input name="password" type="password" autocomplete="current-password" required v-model="password" />
      </label>
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <button class="primary" type="submit" :disabled="busy">
        进入工作台
        <ArrowRight />
      </button>
    </form>
  </div>
</template>
