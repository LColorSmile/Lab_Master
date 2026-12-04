import { createApp } from 'vue'
import { createPinia } from 'pinia'
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/message-box/style/css'
import {
  Odometer, MagicStick, ChatDotRound, Monitor, Calendar, Tools, DataAnalysis,
  Setting, CircleClose, User, Menu, Plus, Warning, Document, UserFilled,
  Collection, Clock, Folder, CaretTop, CaretBottom
} from '@element-plus/icons-vue'
import App from './App.vue'
import router from './router'
import './styles/index.css'

const app = createApp(App)

// 字符串形式的菜单、统计卡片图标需要全局注册；静态图标由各页面按需引入。
const dynamicIcons = {
  Odometer, MagicStick, ChatDotRound, Monitor, Calendar, Tools, DataAnalysis,
  Setting, CircleClose, User, Menu, Plus, Warning, Document, UserFilled,
  Collection, Clock, Folder, CaretTop, CaretBottom
}
for (const [key, component] of Object.entries(dynamicIcons)) {
  app.component(key, component)
}

app.use(createPinia())
app.use(router)

app.mount('#app')
