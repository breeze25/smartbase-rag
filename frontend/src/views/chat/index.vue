<!-- Modified for the SmartBase release. See ATTRIBUTION.md for attribution. -->
<script setup lang="ts">
import ChatList from './modules/chat-list.vue';
import InputBox from './modules/input-box.vue';
</script>

<template>
  <div class="min-h-0 flex-col gap-4">
    <header class="chat-header">
      <h1>智域 SmartBase</h1>
      <p>基于知识库中的文档提问，查看回答引用的资料。</p>
    </header>
    <ChatList />
    <InputBox />
  </div>
</template>

<style scoped>
.chat-header {
  padding: 20px 24px;
  border: 1px solid rgb(var(--primary-color) / 24%);
  border-radius: 12px;
  background: linear-gradient(110deg, rgb(var(--primary-color) / 14%), rgb(var(--primary-color) / 3%));
}

.chat-header h1 {
  margin: 0;
  font-size: clamp(22px, 4vw, 32px);
  font-weight: 700;
  line-height: 1.25;
}

.chat-header p {
  margin: 8px 0 0;
  line-height: 1.5;
}
</style>
