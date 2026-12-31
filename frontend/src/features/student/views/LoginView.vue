<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppIcon from '../../../shared/components/AppIcon.vue'
import { toApiFailure, toErrorMessage } from '../../../shared/http'
import { USE_MOCK } from '../../../shared/config'
import { homeOf, useSessionStore } from '../stores/session'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()

const form = reactive({ loginId: '', password: '' })
const errors = reactive({ loginId: '', password: '', form: '' })
const submitting = ref(false)

function validate(): boolean {
  errors.loginId = form.loginId.trim() ? '' : '请输入学号或账号'
  errors.password = form.password ? '' : '请输入密码'
  return !errors.loginId && !errors.password
}

async function submit(): Promise<void> {
  errors.form = ''
  if (!validate()) return
  submitting.value = true
  try {
    const role = await session.login(form.loginId, form.password)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : ''
    await router.replace(redirect && redirect.startsWith('/') ? redirect : homeOf(role))
  } catch (error) {
    errors.form = toApiFailure(error)?.status === 401 ? '登录失败，请检查账号或密码' : toErrorMessage(error, '登录失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <section class="login-card glass-card glass-card--lg">
      <header class="login-card__head">
        <span class="brand">
          <span class="brand__mark"><AppIcon name="wrench" :size="20" /></span>
          <span class="brand__text">校园宿舍报修</span>
        </span>
        <h1>欢迎登录</h1>
        <p>宿舍水电、门锁、设施故障在线报修，进度实时可查</p>
      </header>

      <form class="login-form" novalidate @submit.prevent="submit">
        <div class="field">
          <label class="field__label" for="loginId">学号 / 账号</label>
          <input
            id="loginId"
            v-model="form.loginId"
            class="input"
            :class="{ 'input--invalid': errors.loginId }"
            type="text"
            name="loginId"
            autocomplete="username"
            placeholder="请输入学号或账号"
            :aria-invalid="!!errors.loginId"
            aria-describedby="loginId-error"
            @input="errors.loginId = ''; errors.form = ''"
          />
          <span v-if="errors.loginId" id="loginId-error" class="field__error">{{ errors.loginId }}</span>
        </div>

        <div class="field">
          <label class="field__label" for="password">密码</label>
          <input
            id="password"
            v-model="form.password"
            class="input"
            :class="{ 'input--invalid': errors.password }"
            type="password"
            name="password"
            autocomplete="current-password"
            placeholder="请输入密码"
            :aria-invalid="!!errors.password"
            aria-describedby="password-error"
            @input="errors.password = ''; errors.form = ''"
          />
          <span v-if="errors.password" id="password-error" class="field__error">{{ errors.password }}</span>
        </div>

        <p v-if="errors.form" class="callout callout--danger" role="alert">
          <AppIcon name="alert" :size="16" class="callout__icon" />
          <span class="callout__body">{{ errors.form }}</span>
        </p>

        <button type="submit" class="btn btn--primary btn--lg btn--block" :disabled="submitting">
          <AppIcon v-if="submitting" name="refresh" :size="16" class="spin" />
          <span>{{ submitting ? '登录中…' : '登录' }}</span>
        </button>
      </form>

      <p v-if="USE_MOCK" class="login-card__demo">
        演示账号：学生 <code>20240101</code> · 宿管 <code>admin</code> · 维修 <code>worker</code>，密码均为 <code>123456</code>
      </p>
    </section>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: 40px 24px;
}

.login-card {
  width: min(560px, 100%);
  display: flex;
  flex-direction: column;
  gap: 26px;
  padding: 48px 52px;
  background:
    radial-gradient(110% 90% at 0% 0%, rgba(59, 130, 246, 0.2), transparent 56%),
    radial-gradient(90% 80% at 100% 100%, rgba(99, 102, 241, 0.16), transparent 60%),
    var(--glass-bg-strong);
}

.login-card__head {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  text-align: center;
}

.login-card__head h1 {
  margin-top: 10px;
  font-size: clamp(26px, 3vw, 32px);
  font-weight: 800;
  letter-spacing: -0.01em;
}

.login-card__head p {
  font-size: 14px;
  color: var(--c-text-2);
}

.login-form {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.login-card__demo {
  font-size: 12px;
  line-height: 1.7;
  text-align: center;
  color: var(--c-text-3);
}

.login-card__demo code {
  padding: 1px 6px;
  border-radius: 6px;
  background: rgba(37, 99, 235, 0.08);
  color: var(--c-primary-deep);
  font-family: 'SF Mono', Consolas, monospace;
}

.brand {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  font-weight: 800;
  font-size: 15px;
}

.brand__mark {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: 13px;
  color: #fff;
  background: linear-gradient(135deg, #3b82f6, #4f46e5);
  box-shadow: 0 10px 18px -10px rgba(37, 99, 235, 0.7), inset 0 1px 0 rgba(255, 255, 255, 0.35);
}

.spin {
  animation: spin 0.9s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 600px) {
  .login-page {
    padding: 24px 16px;
  }

  .login-card {
    padding: 32px 24px;
    gap: 22px;
  }
}
</style>
