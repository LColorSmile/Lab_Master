<template>
  <div class="not-found">
    <div class="content">
      <h1>404</h1>
      <p>抱歉，您访问的页面不存在</p>
      <el-button type="primary" @click="$router.push('/dashboard')">返回首页</el-button>
    </div>
  </div>
</template>

<script setup>
</script>

<style scoped>
.not-found {
  width: 100%;
  height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f5f7fa;
}
.content {
  text-align: center;
}
h1 {
  font-size: 120px;
  font-weight: 800;
  color: #409eff;
  line-height: 1;
  margin-bottom: 16px;
}
p {
  font-size: 16px;
  color: #909399;
  margin-bottom: 24px;
}
</style>
