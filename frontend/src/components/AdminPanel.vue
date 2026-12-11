<script setup>
import { ArrowRight, CalendarClock, CircleAlert, CircleCheck, Link2, Plus, RotateCcw, Search, ShieldOff, UserRound, UsersRound } from 'lucide-vue-next';
import { computed, ref } from 'vue';
import { api, formatExpiry, statusLabels } from '../api.js';

const email = ref('');
const result = ref(null);
const loading = ref(false);
const action = ref('issue');
const days = ref(30);
const binding = ref('');
const error = ref('');
const notice = ref('');
let lastOperation;

const actions = {
  issue: '发放新订阅',
  bind: '绑定已有订阅',
  renew: '续期',
  revoke: '停用',
  restore: '恢复',
};
const actionIcons = { issue: Plus, bind: Link2, renew: CalendarClock, revoke: ShieldOff, restore: RotateCcw };
const successMessages = {
  issue: '订阅已发放。',
  bind: '订阅已绑定。',
  renew: '订阅已续期。',
  revoke: '订阅已停用。',
  restore: '订阅已恢复。',
};
const subscription = computed(() => result.value?.subscription);
const options = computed(() => {
  const status = subscription.value?.status || 'PENDING';
  if (status === 'PENDING') return ['issue', 'bind'];
  if (status === 'REVOKED') return ['renew', 'restore'];
  return ['renew', 'revoke'];
});

async function search() {
  if (loading.value) return;
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.value.trim())) {
    error.value = '请输入有效的用户邮箱。';
    return;
  }
  loading.value = true;
  error.value = '';
  notice.value = '';
  result.value = null;
  try {
    result.value = await api('/admin/subscriptions?email=' + encodeURIComponent(email.value.trim()));
    action.value = options.value[0];
  } catch (cause) {
    error.value = cause.message;
  } finally {
    loading.value = false;
  }
}

async function change() {
  if (loading.value || !result.value) return;
  error.value = '';
  notice.value = '';
  const operation = { email: result.value.email, action: action.value };
  if (action.value === 'issue' || action.value === 'renew') {
    operation.days = Number(days.value);
    if (!Number.isInteger(operation.days) || operation.days < 1 || operation.days > 3650) {
      error.value = '有效天数须为 1 至 3650 的整数。';
      return;
    }
  }
  if (action.value === 'bind') {
    operation.id = binding.value.trim();
    if (!operation.id) {
      error.value = '请输入领取链接或订阅编号。';
      return;
    }
  }
  const signature = JSON.stringify(operation);
  if (lastOperation?.signature !== signature) {
    lastOperation = { signature, id: crypto.randomUUID() };
  }
  loading.value = true;
  try {
    result.value = await api('/admin/subscriptions', { ...operation, requestId: lastOperation.id });
    notice.value = successMessages[operation.action];
    action.value = options.value[0];
    binding.value = '';
    lastOperation = null;
  } catch (cause) {
    error.value = cause.message;
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <section class="subscription-console" aria-labelledby="admin-title">
    <h1 id="admin-title">订阅管理</h1>
    <section class="lookup" aria-label="查找用户">
      <form @submit="search">
        <div class="lookup-fields">
          <label class="field" for="lookup-email">
            <span>用户邮箱</span>
            <span class="search-control">
              <Search :size="17" aria-hidden="true" />
              <input id="lookup-email" v-model="email" type="email" autocomplete="off" maxlength="254"
                     placeholder="name@example.com" required @keydown.enter.prevent="search">
            </span>
          </label>
          <component :is="'button'" class="action-button primary" type="button" :disabled="loading" @click="search">
            查询用户 <ArrowRight :size="16" aria-hidden="true" />
          </component>
        </div>
      </form>
    </section>
    <p v-if="error" class="feedback error" role="alert"><CircleAlert :size="16" aria-hidden="true" />{{ error }}</p>
    <p v-if="notice" class="feedback success" role="status"><CircleCheck :size="16" aria-hidden="true" />{{ notice }}</p>
    <section v-if="result" class="lookup-result" aria-labelledby="result-title" :aria-busy="loading">
      <header class="result-header">
        <span class="result-symbol" aria-hidden="true"><UserRound :size="19" /></span>
        <h2 id="result-title">{{ result.email }}</h2>
        <span class="status result-status" :class="(subscription?.status || 'PENDING').toLowerCase()">
          {{ statusLabels[subscription?.status || 'PENDING'] }}
        </span>
      </header>
      <p v-if="subscription?.expiresAt" class="expiry">
        <CalendarClock :size="16" aria-hidden="true" />
        <span>到期时间</span>
        <strong>{{ formatExpiry(subscription.expiresAt) }}</strong>
        <span>北京时间</span>
      </p>
      <form @submit="change">
        <div class="operation">
          <div class="action-options" role="group" aria-label="订阅操作">
            <component :is="'button'" v-for="item in options" :key="item" class="action-option" type="button"
                       :aria-pressed="action === item" :disabled="loading" @click="action = item">
              <component :is="actionIcons[item]" :size="15" aria-hidden="true" />{{ actions[item] }}
            </component>
          </div>
          <label v-if="action === 'issue' || action === 'renew'" class="field operation-field">
            <span>有效天数</span>
            <input v-model="days" type="number" min="1" max="3650" required @keydown.enter.prevent="change">
          </label>
          <label v-if="action === 'bind'" class="field operation-field">
            <span>现有领取链接或订阅编号</span>
            <input v-model="binding" type="text" maxlength="300" required @keydown.enter.prevent="change">
          </label>
          <p v-if="action === 'revoke'" class="operation-warning">停用后，用户将无法刷新订阅或重新连接。</p>
          <component :is="'button'" class="action-button" :class="action === 'revoke' ? 'destructive' : 'primary'"
                     type="button" :disabled="loading" @click="change">
            <component :is="actionIcons[action]" :size="16" aria-hidden="true" />{{ actions[action] }}
          </component>
        </div>
      </form>
    </section>
    <section v-else class="empty-result" :aria-busy="loading" aria-live="polite">
      <UsersRound :size="23" aria-hidden="true" />
      <span>{{ loading ? '正在查询' : '等待查询用户' }}</span>
    </section>
  </section>
</template>

<style scoped>
.subscription-console { min-width: 0; }
.subscription-console h1 { margin-bottom: 22px; }
.lookup { padding: 19px 22px; border: 1px solid var(--line); border-radius: 8px; background: var(--surface); }
.lookup-fields { display: grid; grid-template-columns: minmax(0, 480px) auto; gap: 10px; align-items: end; justify-content: start; }
.search-control { display: block; position: relative; }
.search-control > svg { position: absolute; z-index: 1; top: 13px; left: 12px; color: var(--muted); pointer-events: none; }
.search-control input { padding-left: 37px; }
.action-button { min-height: 43px; display: inline-flex; align-items: center; justify-content: center; gap: 8px; white-space: nowrap; padding: 0 14px; border-radius: 6px; border: 1px solid transparent; font-size: 13px; font-weight: 650; }
.primary { color: #fff; background: #17664f; }
.primary:not(:disabled):hover { background: #104e3c; }
.destructive { color: #fff; background: #9c3443; }
.destructive:not(:disabled):hover { background: #7e2332; }
.feedback { display: flex; align-items: center; gap: 8px; margin: 12px 0 0; }
.feedback > svg, .expiry > svg { flex: none; }
.lookup-result { background: var(--surface); margin-top: 16px; padding: 22px; border: 1px solid var(--line); border-radius: 8px; }
.result-header { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; gap: 11px; align-items: center; }
.result-header h2 { overflow-wrap: anywhere; font-size: 16px; }
.result-symbol { display: grid; place-items: center; width: 36px; height: 36px; border-radius: 6px; color: #17664f; background: #e4f0eb; }
.result-status { display: inline-flex; align-items: center; gap: 6px; }
.result-status::before { content: ''; width: 6px; height: 6px; border-radius: 50%; background: currentColor; }
.expiry { display: flex; flex-wrap: wrap; align-items: center; gap: 7px; margin-top: 14px; color: var(--muted); font-size: 13px; }
.expiry strong { color: var(--ink); font-variant-numeric: tabular-nums; }
.operation { display: grid; gap: 13px; justify-items: start; border-top: 1px solid var(--line); padding-top: 16px; margin-top: 18px; }
.action-options { display: flex; max-width: 100%; flex-wrap: wrap; gap: 6px; }
.action-option { display: inline-flex; align-items: center; gap: 7px; min-height: 37px; padding: 0 10px; border: 1px solid var(--line); border-radius: 6px; background: var(--surface); color: var(--muted); font-size: 13px; }
.action-option:hover { color: var(--ink); background: #f6f7f8; }
.action-option[aria-pressed='true'] { background: #e4f0eb; border-color: #b2cebf; color: #12533f; font-weight: 650; }
.operation-field { width: min(100%, 380px); }
.operation-warning { color: #842b35; font-size: 13px; }
.empty-result { display: grid; justify-items: center; gap: 9px; margin-top: 18px; padding: 38px 16px; border: 1px dashed var(--line); border-radius: 8px; color: var(--muted); font-size: 13px; }

@media (max-width: 600px) {
  .lookup, .lookup-result { padding: 16px; }
  .subscription-console h1 { margin-bottom: 16px; }
}
@media (max-width: 390px) {
  .lookup-fields { grid-template-columns: minmax(0, 1fr); }
  .lookup-fields > .action-button { justify-self: start; }
  .result-header { grid-template-columns: 36px minmax(0, 1fr); }
  .result-status { grid-column: 2; justify-self: start; }
}
</style>
