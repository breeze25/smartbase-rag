<!-- Modified for the SmartBase release. See ATTRIBUTION.md for attribution. -->
<script setup lang="ts">
import { NScrollbar } from 'naive-ui';
import { VueMarkdownItProvider } from 'vue-markdown-shiki';
import ChatMessage from './chat-message.vue';

defineOptions({
  name: 'ChatList'
});

const chatStore = useChatStore();
const appStore = useAppStore();
const { list, sessionId } = storeToRefs(chatStore);

const loading = ref(false);
const scrollbarRef = ref<InstanceType<typeof NScrollbar>>();

watch(() => [...list.value], scrollToBottom);

function scrollToBottom() {
  setTimeout(() => {
    scrollbarRef.value?.scrollBy({
      top: 999999999999999,
      behavior: 'auto'
    });
  }, 100);
}

const range = ref<[number, number]>([dayjs().subtract(7, 'day').valueOf(), dayjs().add(1, 'day').valueOf()]);

const params = computed(() => {
  return {
    start_date: dayjs(range.value[0]).format('YYYY-MM-DD'),
    end_date: dayjs(range.value[1]).format('YYYY-MM-DD')
  };
});

watch(
  params,
  async (currentParams, _, onCleanup) => {
    let active = true;
    onCleanup(() => {
      active = false;
    });
    const currentMessages = list.value;
    const messageCount = currentMessages.length;

    loading.value = true;
    try {
      const { error, data } = await request<Api.Chat.Message[]>({
        url: 'users/conversation',
        params: currentParams
      });
      if (active && !error && list.value === currentMessages && currentMessages.length === messageCount) {
        list.value = data;
      }
    } finally {
      if (active) loading.value = false;
    }
  },
  { immediate: true }
);

onMounted(() => {
  chatStore.scrollToBottom = scrollToBottom;
});
</script>

<template>
  <Suspense>
    <NScrollbar ref="scrollbarRef" class="h-0 flex-auto">
      <Teleport defer to="#header-extra" :disabled="appStore.isMobile">
        <div class="px-10 lt-sm:mb-3 lt-sm:px-0">
          <NForm :model="params" label-placement="left" :show-feedback="false" :inline="!appStore.isMobile">
            <NFormItem label="时间">
              <NDatePicker v-model:value="range" type="daterange" />
            </NFormItem>
          </NForm>
        </div>
      </Teleport>
      <NSpin :show="loading">
        <VueMarkdownItProvider>
          <ChatMessage v-for="(item, index) in list" :key="index" :msg="item" :session-id="sessionId" />
        </VueMarkdownItProvider>
      </NSpin>
    </NScrollbar>
  </Suspense>
</template>

<style scoped lang="scss"></style>
