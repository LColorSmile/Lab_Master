<script setup>
import { onLaunch, onShow, onHide } from '@dcloudio/uni-app'
import { session } from './services/session'
import { startReminders, stopReminders } from './services/reminders'

onLaunch(() => {
  uni.$on('session-cleared', stopReminders)
  uni.onNetworkStatusChange(({ isConnected }) => {
    session.online = isConnected
    uni.$emit('network-change', isConnected)
    if (isConnected) startReminders(); else stopReminders()
  })
  uni.getNetworkType({ success: r => { session.online = r.networkType !== 'none' } })
})
onShow(() => { session.visible = true; startReminders() })
onHide(() => { session.visible = false; stopReminders(); uni.$emit('app-hidden') })
</script>
<style src="./styles.css"></style>
<style>
/* #ifdef H5 */
/* H5 使用 uni-* 元素；小程序由 styles.css 中的原生选择器提供样式。 */
uni-app{font-family:-apple-system,BlinkMacSystemFont,"Segoe UI","Microsoft YaHei",sans-serif;color:#182e4b;line-height:1.6;font-size:28rpx}
uni-view,uni-text,uni-input,uni-textarea,uni-button{box-sizing:border-box}
uni-button{font-size:28rpx;line-height:1.5;margin:0;padding:22rpx 28rpx;border-radius:20rpx;background:#edf2fd;color:#2454c7;font-weight:600}
uni-button::after{border:none}uni-button[disabled]{opacity:.5}uni-button.primary{background:#3266ed;color:#fff}uni-button.danger{background:#fff0ee;color:#c64135}uni-button.small{padding:14rpx 24rpx;font-size:25rpx}uni-button.ghost{background:transparent;color:#65758e;font-weight:400}.actions uni-button{flex:1}
uni-input,uni-textarea{background:#f5f7fc;border:1rpx solid #e4eaf5;border-radius:16rpx;padding:22rpx;width:100%;font-size:28rpx;color:#182e4b}uni-input{height:88rpx}uni-textarea{min-height:190rpx}
uni-input .uni-input-input,uni-textarea .uni-textarea-textarea{padding:0;border:0;border-radius:0;background:transparent;height:100%;min-height:0;font:inherit}
.details .row uni-text:last-child{text-align:right;max-width:70%;overflow-wrap:anywhere}
/* #endif */
</style>
