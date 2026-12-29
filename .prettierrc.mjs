import java from './tools/node_modules/prettier-plugin-java/dist/index.mjs'

// 代码风格由仓库固定版本控制，避免不同编辑器保存后出现整文件差异。
export default {
  plugins: [java],
  printWidth: 110,
  singleQuote: true,
  htmlWhitespaceSensitivity: 'ignore',
  semi: false,
  endOfLine: 'lf',
  overrides: [{ files: '*.java', options: { tabWidth: 4, printWidth: 120 } }],
}
