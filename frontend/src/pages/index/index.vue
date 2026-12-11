<script setup>
import { Link2, LogOut, PanelsTopLeft, Settings2, UserRound } from 'lucide-vue-next';
import { onMounted, ref } from 'vue';
import { api } from '../../api.js';
import AdminPanel from '../../components/AdminPanel.vue';
import AuthPanel from '../../components/AuthPanel.vue';
import SubscriptionPanel from '../../components/SubscriptionPanel.vue';

const user = ref(null);
const subscription = ref(null);
const loading = ref(true);
const loadingSubscription = ref(false);
const error = ref('');
const subscriptionError = ref('');
const view = ref('subscription');

async function refreshSubscription() {
  if (loadingSubscription.value) return;
  loadingSubscription.value = true;
  subscriptionError.value = '';
  try {
    subscription.value = await api('/subscription');
  } catch (cause) {
    if (cause.status === 401) {
      user.value = null;
      subscription.value = null;
    } else {
      subscriptionError.value = cause.message;
    }
  } finally {
    loadingSubscription.value = false;
  }
}

async function session() {
  loading.value = true;
  error.value = '';
  try {
    user.value = await api('/auth/me');
    view.value = 'subscription';
    await refreshSubscription();
  } catch (cause) {
    if (cause.status !== 401) error.value = cause.message;
    user.value = null;
  } finally {
    loading.value = false;
  }
}

async function logout() {
  error.value = '';
  try {
    await api('/auth/logout', {});
    user.value = null;
    subscription.value = null;
  } catch (cause) {
    error.value = cause.message;
  }
}

function openSubscription() {
  view.value = 'subscription';
  refreshSubscription();
}

onMounted(session);
</script>

<template>
  <div class="portal" :class="{ 'portal-auth': !user }">
    <main v-if="!user || loading" class="page page-center auth-layout">
      <div class="container-tight">
        <div class="brand auth-brand">
          <span class="brand-mark"><Link2 :size="22" :stroke-width="2.4" /></span>
          <span>订阅中心</span>
        </div>
        <p v-if="loading" class="feedback" role="status">正在载入账号。</p>
        <template v-else>
          <p v-if="error" class="feedback error" role="alert">{{ error }}</p>
          <AuthPanel @authenticated="session" />
        </template>
      </div>
    </main>
    <div v-else class="workspace-layout">
      <aside class="workspace-sidebar">
        <div class="brand sidebar-brand">
          <span class="brand-mark"><Link2 :size="19" :stroke-width="2.4" /></span>
          <span>订阅中心</span>
        </div>
        <nav class="dashboard-nav" aria-label="控制台">
          <component :is="'button'" type="button" :aria-current="view === 'subscription' ? 'page' : undefined" :class="{ selected: view === 'subscription' }" @click="openSubscription">
            <PanelsTopLeft :size="18" /> 我的订阅
          </component>
          <component :is="'button'" v-if="user.admin" type="button" :aria-current="view === 'admin' ? 'page' : undefined" :class="{ selected: view === 'admin' }" @click="view = 'admin'">
            <Settings2 :size="18" /> 订阅管理
          </component>
        </nav>
      </aside>
      <header class="site-header workspace-header">
        <div class="header-inner">
          <span class="header-account">
            <UserRound :size="17" aria-hidden="true" />
            <span :title="user.email">{{ user.email }}</span>
          </span>
          <component :is="'button'" type="button" class="outline-button toolbar-button logout" @click="logout"><LogOut :size="16" /> 退出登录</component>
        </div>
      </header>
      <main class="dashboard-content">
        <p v-if="error" class="feedback error" role="alert">{{ error }}</p>
        <AdminPanel v-if="view === 'admin' && user.admin" />
        <SubscriptionPanel v-else :subscription="subscription" :loading="loadingSubscription" :error="subscriptionError" @refresh="refreshSubscription" />
      </main>
    </div>
  </div>
</template>
