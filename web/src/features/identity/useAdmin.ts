import { onMounted, ref } from 'vue'

/** 保存后读取服务端最新版本；冲突时保留草稿，用户决定何时重新加载。 */
export function useAdmin(load: () => Promise<void>) {
  const busy = ref(false),
    error = ref(''),
    notice = ref('')
  async function run(task: () => Promise<void>, message = '') {
    if (busy.value) return
    busy.value = true
    notice.value = error.value = ''
    try {
      await task()
      await load()
      notice.value = message
    } catch (e) {
      error.value = (e as Error).message
    } finally {
      busy.value = false
    }
  }
  const reload = () => run(async () => {})
  onMounted(reload)
  return { busy, error, notice, run, reload }
}
