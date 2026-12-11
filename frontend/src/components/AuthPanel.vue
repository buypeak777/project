<script setup>
import { computed, onUnmounted, ref } from 'vue';
import { ArrowLeft, ArrowRight, CircleAlert, CircleCheck, Eye, EyeOff, KeyRound, LockKeyhole, Mail } from 'lucide-vue-next';
import { api } from '../api.js';

const emit = defineEmits(['authenticated']);
const mode = ref('login');
const email = ref('');
const password = ref('');
const code = ref('');
const visible = ref(false);
const pending = ref(false);
const sending = ref(false);
const cooldown = ref(0);
const error = ref('');
const notice = ref('');
let timer;

const details = {
  login: { title: '登录', action: '登录' },
  register: { title: '注册账号', action: '创建账号', purpose: 'REGISTER' },
  reset: { title: '重置密码', action: '重置密码', purpose: 'RESET' },
};
const screen = computed(() => details[mode.value]);
const validEmail = () => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.value.trim());

function switchMode(value) {
  mode.value = value;
  password.value = '';
  code.value = '';
  visible.value = false;
  error.value = '';
  notice.value = '';
}

async function sendCode() {
  if (!validEmail()) {
    error.value = '请输入有效的邮箱地址。';
    return;
  }
  error.value = '';
  notice.value = '';
  sending.value = true;
  try {
    await api('/auth/codes', { email: email.value.trim(), purpose: screen.value.purpose });
    notice.value = '请查收邮箱里的验证码。';
    cooldown.value = 60;
    clearInterval(timer);
    timer = setInterval(() => {
      cooldown.value -= 1;
      if (!cooldown.value) clearInterval(timer);
    }, 1000);
  } catch (cause) {
    error.value = cause.message;
  } finally {
    sending.value = false;
  }
}

async function submit() {
  if (pending.value || sending.value) return;
  error.value = '';
  notice.value = '';
  if (!validEmail()) {
    error.value = '请输入有效的邮箱地址。';
    return;
  }
  if (screen.value.purpose && !/^\d{6}$/.test(code.value.trim())) {
    error.value = '请输入 6 位邮件验证码。';
    return;
  }
  if (!password.value || (screen.value.purpose && password.value.length < 8)) {
    error.value = screen.value.purpose ? '密码至少需要 8 个字符。' : '请输入密码。';
    return;
  }
  pending.value = true;
  try {
    const body = { email: email.value.trim(), password: password.value };
    if (screen.value.purpose) body.code = code.value.trim();
    await api('/auth/' + mode.value, body);
    if (mode.value === 'login') {
      emit('authenticated');
    } else {
      const completed = mode.value;
      switchMode('login');
      notice.value = completed === 'register' ? '账号已创建，请登录。' : '密码已重置，请重新登录。';
    }
  } catch (cause) {
    error.value = cause.message;
  } finally {
    pending.value = false;
  }
}

onUnmounted(() => clearInterval(timer));
</script>

<template>
  <section class="auth-panel" aria-labelledby="auth-title">
    <div class="card card-md auth-card">
    <div class="card-body">
    <component :is="'button'" v-if="mode !== 'login'" type="button" class="auth-link back-link" :disabled="pending || sending" @click="switchMode('login')">
      <ArrowLeft :size="16" aria-hidden="true" /> 返回登录
    </component>
    <header class="auth-heading"><h1 id="auth-title">{{ screen.title }}</h1></header>
    <p v-if="error" class="auth-notice auth-error" role="alert"><CircleAlert :size="18" aria-hidden="true" />{{ error }}</p>
    <p v-if="notice" class="auth-notice auth-success" role="status"><CircleCheck :size="18" aria-hidden="true" />{{ notice }}</p>
    <form class="auth-form" @submit="submit">
      <label class="auth-field">
        <span>邮箱地址</span>
        <span class="auth-input">
          <Mail :size="17" aria-hidden="true" />
          <input v-model="email" type="email" autocomplete="email" placeholder="name@example.com" maxlength="254" required>
        </span>
      </label>
      <label v-if="screen.purpose" class="auth-field">
        <span>邮件验证码</span>
        <span class="auth-code-row">
          <span class="auth-input">
            <KeyRound :size="17" aria-hidden="true" />
            <input v-model="code" type="text" inputmode="numeric" autocomplete="one-time-code" maxlength="6" pattern="[0-9]{6}" placeholder="6 位验证码" required>
          </span>
          <component :is="'button'" class="code-button" type="button" :disabled="sending || cooldown > 0" @click="sendCode">
            {{ sending ? '发送中' : cooldown ? cooldown + ' 秒' : '发送验证码' }}
          </component>
        </span>
      </label>
      <label :key="mode" class="auth-field">
        <span>{{ mode === 'reset' ? '新密码' : '密码' }}</span>
        <span class="auth-input">
          <LockKeyhole :size="17" aria-hidden="true" />
          <input v-model="password" :type="visible ? 'text' : 'password'" :autocomplete="mode === 'login' ? 'current-password' : 'new-password'"
                 :minlength="mode === 'login' ? undefined : 8" :placeholder="mode === 'login' ? '输入密码' : '至少 8 个字符'" required>
          <component :is="'button'" type="button" class="password-toggle" :aria-label="visible ? '隐藏密码' : '显示密码'" :title="visible ? '隐藏密码' : '显示密码'" @click="visible = !visible">
            <EyeOff v-if="visible" :size="17" />
            <Eye v-else :size="17" />
          </component>
        </span>
      </label>
      <component :is="'button'" v-if="mode === 'login'" class="auth-link password-link" type="button" :disabled="pending" @click="switchMode('reset')">忘记密码</component>
      <up-button class="auth-submit" type="primary" role="button" tabindex="0" :aria-disabled="pending || sending" :loading="pending" :disabled="sending"
                 loading-text="提交中" form-type="submit" @keydown.enter.prevent="submit" @keydown.space.prevent="submit">
        <span class="auth-submit-content">{{ screen.action }}<ArrowRight :size="17" aria-hidden="true" /></span>
      </up-button>
    </form>
    </div>
    </div>
    <footer v-if="mode === 'login'" class="auth-footer">
      <span>还没有账号？</span>
      <component :is="'button'" type="button" class="auth-link text-button" :disabled="pending" @click="switchMode('register')">注册账号</component>
    </footer>
  </section>
</template>

<style scoped>
.auth-panel {
  --auth-ink: #172820;
  --auth-muted: #596d65;
  --auth-accent: #17664f;
  --auth-accent-hover: #10513e;
  --auth-line: #d8e2dc;
  max-width: 440px;
  width: 100%;
  min-width: 0;
  margin: 0 auto;
  padding: 0;
  color: var(--auth-ink);
  background: transparent;
  box-shadow: none;
}

.auth-card { background: #fff; border: 1px solid var(--line); border-radius: 8px; box-shadow: 0 2px 5px #16282009; }
.card-body { padding: 30px; }
.auth-heading { margin-bottom: 23px; text-align: center; }
.auth-heading h1 { margin: 0; font-size: 23px; font-weight: 700; line-height: 1.3; letter-spacing: 0; }
@media (max-width: 480px) { .card-body { padding: 22px; } }
.auth-form :deep(> span) { display: grid; gap: 19px; }
.auth-form { margin: 0; }
.auth-field { display: grid; min-width: 0; gap: 8px; font-size: 14px; font-weight: 650; }
.auth-input {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  min-height: 48px;
  padding: 0 13px;
  border: 1px solid var(--auth-line);
  border-radius: 7px;
  color: #647e73;
  background: #fff;
}
.auth-input:focus-within { border-color: #4b9078; box-shadow: 0 0 0 3px #e6f2eb; }
.auth-input svg { flex: none; }
.auth-input :deep(uni-input) { flex: 1; min-width: 0; height: 46px; line-height: 46px; font-weight: 450; }
.auth-input :deep(input) { border: 0; outline: 0; height: 100%; padding: 0; color: var(--auth-ink); }
.auth-input :deep(.uni-input-placeholder) { color: #6f8077; }
.auth-code-row { display: grid; min-width: 0; grid-template-columns: minmax(0, 1fr) 108px; gap: 10px; }
.code-button {
  min-height: 48px;
  padding: 0 8px;
  border: 1px solid var(--auth-line);
  border-radius: 7px;
  background: #f7f8f4;
  color: var(--auth-accent);
  font-size: 13px;
  font-weight: 650;
  white-space: nowrap;
}
.code-button:not(:disabled):hover { background: #eaf1eb; }
.password-toggle { display: grid; width: 31px; height: 36px; flex: none; place-items: center; margin-right: -6px; padding: 0; border: 0; background: transparent; color: #647e73; }
.password-toggle:hover, .auth-link:hover { color: var(--auth-accent-hover); }
.auth-link {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 0;
  border: 0;
  color: var(--auth-accent);
  background: transparent;
  font-size: 14px;
  font-weight: 650;
}
.auth-link:not(:disabled):hover { text-decoration: underline; }
.back-link { margin-bottom: 15px; }
.password-link { justify-self: end; margin-top: -8px; }
.auth-form :deep(.auth-submit) {
  min-height: 48px;
  margin: 2px 0 0;
  border: 1px solid var(--auth-accent);
  border-radius: 7px;
  background: var(--auth-accent);
  color: #fff;
}
.auth-form :deep(.auth-submit:hover) { border-color: var(--auth-accent-hover); background: var(--auth-accent-hover); }
.auth-submit-content { display: inline-flex; align-items: center; gap: 8px; font-size: 15px; font-weight: 680; }
.auth-footer { display: flex; justify-content: center; gap: 7px; margin-top: 26px; padding-top: 19px; border-top: 1px solid var(--auth-line); color: var(--auth-muted); font-size: 14px; }
.auth-notice { display: flex; align-items: center; gap: 8px; margin: 0 0 17px; padding: 10px 12px; border-radius: 6px; font-size: 13px; line-height: 1.5; }
.auth-notice svg { flex: none; }
.auth-error { color: #8e4220; background: #fff1e7; }
.auth-success { color: var(--auth-accent-hover); background: #e7f3ec; }

@media (max-width: 500px) {
  .auth-heading { margin-bottom: 24px; }
  .auth-heading h1 { font-size: 29px; }
}
</style>
