import { reactive } from 'vue'

const savedUser = localStorage.getItem('insar_user')

export const authState = reactive({
  token: localStorage.getItem('insar_token') || '',
  user: savedUser ? JSON.parse(savedUser) : null
})

export function setSession(token, user) {
  authState.token = token
  authState.user = user
  localStorage.setItem('insar_token', token)
  localStorage.setItem('insar_user', JSON.stringify(user))
}

export function clearSession() {
  authState.token = ''
  authState.user = null
  localStorage.removeItem('insar_token')
  localStorage.removeItem('insar_user')
}
