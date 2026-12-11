<script setup>
import { CalendarClock, Check, Clipboard, FileCode2, Link2, RotateCw, Terminal } from 'lucide-vue-next';
import { computed, ref } from 'vue';
import { formatExpiry, statusLabels } from '../api.js';

const props = defineProps({ subscription: Object, loading: Boolean, error: String });
const emit = defineEmits(['refresh']);
const copied = ref('');
const manual = ref('');
const state = computed(() => props.subscription?.status || 'PENDING');
const detail = {
  PENDING: '管理员发放后，订阅会显示在这里。',
  EXPIRED: '请联系管理员续期。',
  REVOKED: '请联系管理员恢复订阅。',
};
const links = computed(() => [
  { label: 'Clash Verge / Mihomo', format: 'YAML', icon: FileCode2, url: props.subscription?.clashUrl },
  { label: 'v2rayN', format: 'Base64', icon: Terminal, url: props.subscription?.base64Url },
].filter((link) => link.url));

async function copy(link) {
  copied.value = '';
  manual.value = '';
  try {
    await navigator.clipboard.writeText(link.url);
    copied.value = link.label;
  } catch {
    manual.value = link.label;
  }
}
</script>

<template>
  <section class="subscription-view" aria-labelledby="subscription-title" :aria-busy="loading">
    <header class="section-header">
      <h1 id="subscription-title">我的订阅</h1>
      <component :is="'button'" class="outline-button toolbar-button" type="button" :disabled="loading" @click="emit('refresh')">
        <RotateCw :size="15" /> 刷新
      </component>
    </header>
    <p v-if="error" class="feedback error" role="alert">{{ error }}</p>
    <p v-else-if="loading && !subscription" class="feedback" role="status">正在读取订阅。</p>
    <template v-else-if="subscription">
      <section class="panel subscription-summary" aria-labelledby="subscription-name">
        <header class="summary-header">
          <div class="summary-icon"><Link2 :size="20" /></div>
          <h2 id="subscription-name">{{ subscription.name || '订阅状态' }}</h2>
          <span class="status" :class="state.toLowerCase()">{{ statusLabels[state] }}</span>
        </header>
        <div v-if="subscription.expiresAt || detail[state]" class="summary-details">
          <div v-if="subscription.expiresAt" class="expiry">
            <CalendarClock :size="17" />
            <dl>
              <dt>到期时间（北京时间）</dt>
              <dd>{{ formatExpiry(subscription.expiresAt) }}</dd>
            </dl>
          </div>
          <p v-if="detail[state]" class="muted">{{ detail[state] }}</p>
        </div>
      </section>
      <section v-if="state === 'ACTIVE' && links.length" class="client-section" aria-labelledby="client-title">
        <h2 id="client-title">客户端订阅</h2>
        <div class="client-grid">
          <div v-for="link in links" :key="link.label" class="panel client-option">
            <header class="client-header">
              <component :is="link.icon" :size="18" />
              <div>
                <h3>{{ link.label }}</h3>
                <p class="muted">{{ link.format }}</p>
              </div>
            </header>
            <input v-if="manual === link.label" class="manual-link" readonly :value="link.url" :aria-label="link.label + ' 订阅链接'" @focus="$event.target.select()">
            <component :is="'button'" class="outline-button toolbar-button copy-client" type="button" :aria-label="'复制 ' + link.label + ' 订阅'" @click="copy(link)">
              <Check v-if="copied === link.label" :size="15" />
              <Clipboard v-else :size="15" />
              {{ copied === link.label ? '已复制' : '复制订阅' }}
            </component>
          </div>
        </div>
        <span class="copy-status" role="status">{{ copied ? copied + ' 订阅已复制' : '' }}</span>
      </section>
    </template>
  </section>
</template>

<style scoped>
.subscription-view { color: #172820; }
.subscription-summary { padding: 19px; }
.summary-header, .expiry, .client-header { display: flex; align-items: center; gap: 11px; }
.summary-header h2, .client-header > div { flex: 1; min-width: 0; overflow-wrap: anywhere; }
.summary-icon {
  display: grid;
  place-items: center;
  flex: 0 0 38px;
  height: 38px;
  color: #17664f;
  background: #e8f2ed;
  border-radius: 6px;
}
.summary-details { margin-top: 15px; padding-top: 14px; border-top: 1px solid var(--line); }
.summary-details .expiry + p { margin-top: 11px; }
.expiry { align-items: flex-start; }
.expiry svg, .client-header svg { color: #17664f; flex-shrink: 0; }
.expiry dl { margin: 0; }
.expiry dt { color: var(--muted); font-size: 12px; line-height: 1.4; }
.expiry dd { margin: 3px 0 0; font-size: 15px; font-weight: 650; font-variant-numeric: tabular-nums; }
.client-section { margin-top: 24px; }
.client-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; margin-top: 11px; }
.client-option { display: grid; align-content: start; grid-template-columns: minmax(0, 1fr); gap: 12px; padding: 15px; }
.client-header h3 { margin: 0; font-size: 14px; line-height: 1.4; }
.client-header p { font-size: 12px; }
.copy-client { justify-self: start; color: #17664f; }
.manual-link { width: 100%; min-width: 0; padding: 7px; border: 1px solid var(--line); border-radius: 5px; color: inherit; }
.copy-status { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
@media (max-width: 550px) {
  .client-grid { grid-template-columns: minmax(0, 1fr); }
}
</style>
