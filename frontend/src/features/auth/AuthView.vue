<template>
  <div class="auth-screen">
    <aside class="auth-aside">
      <RouterLink class="brand-lockup auth-brand" to="/">
        <span class="brand-mark"><Plane :size="19" :stroke-width="2.3" /></span>
        <span class="brand-name">Flight<span>Log</span></span>
      </RouterLink>
      <div class="auth-aside-copy">
        <span class="eyebrow eyebrow-light">MODEL AIRCRAFT / CLUB LOG</span>
        <p>Every flight,<br />accounted for.</p>
        <div class="auth-coordinate">FL-44.8 / 08.6 <span>·</span> FIELD RECORDS</div>
      </div>
      <div class="auth-aside-footer"><span class="signal-dot" /> SECURE FLIGHT RECORDS</div>
    </aside>

    <main class="auth-main">
      <section class="auth-form-wrap" aria-labelledby="auth-heading">
        <div class="auth-step"><span>01</span><i /></div>
        <p class="eyebrow">{{ registering ? 'NEW PILOT ACCOUNT' : 'MEMBER ACCESS' }}</p>
        <h1 id="auth-heading">{{ registering ? 'Create your account' : 'Welcome back' }}</h1>
        <p class="auth-subtitle">{{ registering ? 'Join your club’s flight log.' : 'Sign in to your flight operations workspace.' }}</p>

        <form class="auth-form" novalidate @submit.prevent="submit">
          <template v-if="registering">
            <label class="field-label" for="name">Name</label>
            <div class="input-wrap" :class="{ 'input-invalid': fieldErrors.name }">
              <UserRound :size="17" />
              <input id="name" v-model.trim="form.name" autocomplete="name" required maxlength="120"
                placeholder="Your display name" :aria-invalid="Boolean(fieldErrors.name)" />
            </div>
            <span v-if="fieldErrors.name" class="field-error">{{ fieldErrors.name }}</span>

            <label class="field-label" for="email">Email</label>
            <div class="input-wrap" :class="{ 'input-invalid': fieldErrors.email }">
              <Mail :size="17" />
              <input id="email" v-model.trim="form.email" type="email" autocomplete="email" required maxlength="254"
                placeholder="pilot+club@example.org" :aria-invalid="Boolean(fieldErrors.email)" />
            </div>
            <span v-if="fieldErrors.email" class="field-error">{{ fieldErrors.email }}</span>
          </template>

          <label class="field-label" for="username">{{ registering ? 'Username' : 'Username or email' }}</label>
          <div class="input-wrap" :class="{ 'input-invalid': fieldErrors.username }">
            <UserRound :size="17" />
            <input id="username" v-model.trim="form.username" autocomplete="username" required minlength="3"
              maxlength="64" :placeholder="registering ? 'Your username' : 'Username or email'"
              :aria-invalid="Boolean(fieldErrors.username)" />
          </div>
          <span v-if="fieldErrors.username" class="field-error">{{ fieldErrors.username }}</span>

          <div class="password-label-row">
            <label class="field-label" for="password">Password</label>
          </div>
          <div class="input-wrap" :class="{ 'input-invalid': fieldErrors.password }">
            <LockKeyhole :size="17" />
            <input id="password" v-model="form.password" :type="passwordVisible ? 'text' : 'password'"
              :autocomplete="registering ? 'new-password' : 'current-password'" required
              :minlength="registering ? 8 : 1" maxlength="100" placeholder="Enter password"
              :aria-invalid="Boolean(fieldErrors.password)"
              :aria-describedby="fieldErrors.password ? 'password-error password-hint' : 'password-hint'" />
            <button class="password-toggle" type="button" :aria-label="passwordVisible ? 'Hide password' : 'Show password'"
              @click="passwordVisible = !passwordVisible">
              <EyeOff v-if="passwordVisible" :size="17" /><Eye v-else :size="17" />
            </button>
          </div>
          <span v-if="fieldErrors.password" id="password-error" class="field-error" role="alert">
            {{ fieldErrors.password }}
          </span>
          <p id="password-hint" class="field-hint">
            {{ registering ? 'Use 8–100 characters. ' : '' }}Password must not exceed 72 UTF-8 bytes.
            <template v-if="registering"> New accounts are registered as pilots.</template>
          </p>

          <div v-if="formError" class="form-error" role="alert"><CircleAlert :size="17" /> {{ formError }}</div>
          <button class="button button-primary auth-submit" type="submit" :disabled="busy">
            <LoaderCircle v-if="busy" class="spin" :size="17" />
            <span>{{ busy ? 'Please wait…' : registering ? 'Create account' : 'Sign in' }}</span>
            <ArrowRight v-if="!busy" :size="17" />
          </button>
        </form>

        <div class="auth-switch">
          <span>{{ registering ? 'Already part of the club?' : 'New to FlightLog?' }}</span>
          <RouterLink :to="registering ? '/login' : '/register'">{{ registering ? 'Sign in' : 'Create an account' }}</RouterLink>
        </div>
        <p class="auth-terms">Your flight records are visible to your club according to your assigned role.</p>
      </section>
    </main>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ArrowRight, CircleAlert, Eye, EyeOff, LoaderCircle, LockKeyhole, Mail, Plane, UserRound } from '@lucide/vue'
import { ApiError } from '../../api/client'
import { useAuthStore } from '../../stores/auth'
import { passwordExceedsUtf8ByteLimit } from './passwordValidation'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const registering = computed(() => route.name === 'register')
const busy = ref(false)
const passwordVisible = ref(false)
const formError = ref('')
const fieldErrors = reactive<Record<string, string>>({})
const form = reactive({ name: '', username: '', email: '', password: '' })

const EMAIL_PATTERN = /^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/

async function submit(): Promise<void> {
  formError.value = ''
  Object.keys(fieldErrors).forEach((key) => delete fieldErrors[key])
  if (registering.value) {
    if (form.name.trim().length < 1) fieldErrors.name = 'Enter a display name.'
    if (form.email.trim().length < 1) fieldErrors.email = 'Enter an email address.'
    else if (!EMAIL_PATTERN.test(form.email.trim())) fieldErrors.email = 'Enter a valid email address.'
    if (!/^[A-Za-z0-9._-]{3,64}$/.test(form.username)) {
      fieldErrors.username = 'Use 3 to 64 letters, digits, dots, underscores, or hyphens.'
    }
  } else if (form.username.length < 1) {
    fieldErrors.username = 'Enter your username or email.'
  }
  if (form.password.length < (registering.value ? 8 : 1)) {
    fieldErrors.password = registering.value ? 'Use at least 8 characters.' : 'Enter your password.'
  }
  if (passwordExceedsUtf8ByteLimit(form.password)) {
    fieldErrors.password = 'Password must not exceed 72 UTF-8 bytes.'
  }
  if (Object.keys(fieldErrors).length > 0) return

  busy.value = true
  try {
    if (registering.value) {
      await auth.register({
        name: form.name.trim(), username: form.username.trim(), email: form.email.trim(),
        password: form.password,
      })
    } else {
      await auth.login({ username: form.username.trim(), password: form.password })
    }
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    await router.push(redirect)
  } catch (error) {
    if (error instanceof ApiError) {
      Object.assign(fieldErrors, error.fieldErrors)
      formError.value = error.status === 401 ? 'Username or password was not recognized.' : error.message
    } else {
      formError.value = 'Unable to sign in right now. Try again.'
    }
  } finally {
    busy.value = false
  }
}
</script>