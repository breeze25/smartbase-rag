<!-- Modified for the SmartBase release. See ATTRIBUTION.md for attribution. -->
<script setup lang="ts">
const chatStore = useChatStore();
const { input, list, wsStatus, wsData } = storeToRefs(chatStore);
const agentMode = ref(false);
let agentRequest: AbortController | undefined;

const latestMessage = computed(() => {
  return list.value[list.value.length - 1] ?? {};
});

const isSending = computed(() => {
  return (
    latestMessage.value?.role === 'assistant' && ['loading', 'pending'].includes(latestMessage.value?.status || '')
  );
});

const sendDisabled = computed(() => {
  const usesAgent = isSending.value ? Boolean(latestMessage.value.agent) : agentMode.value;
  return (!input.value.message && !isSending.value) || (!usesAgent && wsStatus.value !== 'OPEN');
});

watch(wsData, val => {
  const data = JSON.parse(val);
  const assistant = list.value[list.value.length - 1];
  if (!assistant || assistant.role !== 'assistant' || assistant.agent) return;

  if (data.type === 'completion' && data.status === 'finished' && assistant.status !== 'error')
    assistant.status = 'finished';
  if (data.error) assistant.status = 'error';
  else if (data.chunk) {
    assistant.status = 'loading';
    assistant.content += data.chunk;
  }
});

const cancelAgentRequest = () => {
  if (!agentRequest) return;
  agentRequest.abort();
  agentRequest = undefined;
  if (latestMessage.value.agent && latestMessage.value.status === 'pending') list.value.pop();
};

onBeforeUnmount(cancelAgentRequest);

const handleSend = async () => {
  if (sendDisabled.value) return;
  //  判断是否正在发送, 如果发送中，则停止ai继续响应
  if (isSending.value) {
    if (latestMessage.value.agent) {
      cancelAgentRequest();
      return;
    }
    const { error, data } = await request<Api.Chat.Token>({ url: '/chat/websocket-token' });
    if (error) return;

    chatStore.wsSend(JSON.stringify({ type: 'stop', _internal_cmd_token: data.cmdToken }));

    list.value[list.value.length - 1].status = 'finished';
    if (!latestMessage.value.content) list.value.pop();
    return;
  }

  const message = input.value.message;
  list.value.push({
    content: message,
    role: 'user'
  });
  list.value.push({
    content: '',
    role: 'assistant',
    status: 'pending',
    ...(agentMode.value ? { agent: { steps: [], sources: [], durationMs: 0 } } : {})
  });
  input.value.message = '';

  if (!agentMode.value) {
    chatStore.wsSend(message);
    return;
  }

  const assistant = list.value[list.value.length - 1];
  const controller = new AbortController();
  agentRequest = controller;
  try {
    const { data, error } = await request<Api.Chat.AgentAnswer>({
      url: '/chat/agent',
      method: 'POST',
      data: { message },
      signal: controller.signal,
      timeout: 60000
    });
    if (agentRequest !== controller) return;
    if (error || !data) {
      assistant.status = 'error';
      return;
    }
    assistant.content = data.answer;
    assistant.agent = { steps: data.steps ?? [], sources: data.sources, durationMs: data.durationMs ?? 0 };
    assistant.status = 'finished';
  } catch {
    if (agentRequest === controller) assistant.status = 'error';
  } finally {
    if (agentRequest === controller) agentRequest = undefined;
  }
};

const inputRef = ref();
const sampleQuestions = ['这份资料的主要结论是什么？', '请列出文档中的操作步骤并注明来源。'];

function selectQuestion(question: string) {
  input.value.message = question;
  nextTick(() => inputRef.value?.focus());
}

// 手动插入换行符（确保所有浏览器兼容）
const insertNewline = () => {
  const textarea = inputRef.value;
  const start = textarea.selectionStart;
  const end = textarea.selectionEnd;

  // 在光标位置插入换行符
  input.value.message = `${input.value.message.substring(0, start)}\n${input.value.message.substring(end)}`;

  // 更新光标位置（在插入的换行符之后）
  nextTick(() => {
    textarea.selectionStart = start + 1;
    textarea.selectionEnd = start + 1;
    textarea.focus(); // 确保保持焦点
  });
};

// ctrl + enter 换行
// enter 发送
const handShortcut = (e: KeyboardEvent) => {
  if (e.key === 'Enter' && !e.isComposing) {
    e.preventDefault();

    if (!e.shiftKey && !e.ctrlKey) {
      handleSend();
    } else insertNewline();
  }
};
</script>

<template>
  <div class="relative w-full b-1 b-#1c1c1c20 bg-#fff p-4 card-wrapper dark:bg-#1c1c1c">
    <div v-if="!list.length && !input.message" class="mb-3 flex flex-wrap gap-2">
      <NButton v-for="question in sampleQuestions" :key="question" size="small" secondary @click="selectQuestion(question)">
        {{ question }}
      </NButton>
    </div>
    <textarea
      ref="inputRef"
      v-model.trim="input.message"
      aria-label="向知识库提问"
      placeholder="输入问题，例如：这份资料的主要结论是什么？"
      class="min-h-10 w-full cursor-text resize-none b-none bg-transparent color-#333 caret-[rgb(var(--primary-color))] outline-none dark:color-#f1f1f1"
      @keydown="handShortcut"
    />
    <div class="flex flex-wrap items-center justify-between gap-2 pt-2">
      <div v-if="!agentMode" class="flex items-center text-18px color-gray-500">
        <NText class="text-14px">流式连接：</NText>
        <icon-eos-icons:loading v-if="wsStatus === 'CONNECTING'" class="color-yellow" />
        <icon-fluent:plug-connected-checkmark-20-filled v-else-if="wsStatus === 'OPEN'" class="color-green" />
        <icon-tabler:plug-connected-x v-else class="color-red" />
      </div>
      <div class="ml-auto flex items-center gap-2">
        <NText class="text-14px">知识库 Agent</NText>
        <NSwitch v-model:value="agentMode" :disabled="isSending" aria-label="知识库 Agent" />
        <NButton :disabled="sendDisabled" :aria-label="isSending ? '停止生成' : '发送问题'" strong circle type="primary" @click="handleSend">
          <template #icon>
            <icon-material-symbols:stop-rounded v-if="isSending" />
            <icon-guidance:send v-else />
          </template>
        </NButton>
      </div>
    </div>
  </div>
</template>

<style scoped></style>
