<template>
  <main class="login-page">
    <section class="login-box">
      <h1 class="login-title">InSAR形变监测可视化平台</h1>

      <el-form ref="formRef" class="login-form" :model="form" :rules="rules" @submit.prevent="submit">
        <el-form-item prop="username">
          <el-input v-model="form.username" size="large" autocomplete="username" placeholder="请输入用户名">
            <template #prefix>
              <el-icon><User /></el-icon>
            </template>
          </el-input>
        </el-form-item>

        <el-form-item prop="password">
          <el-input
            v-model="form.password"
            type="password"
            size="large"
            autocomplete="current-password"
            placeholder="请输入密码"
            show-password
          >
            <template #prefix>
              <el-icon><Lock /></el-icon>
            </template>
          </el-input>
        </el-form-item>

        <div class="login-actions">
          <el-button class="more-button" size="large" native-type="button">了解更多</el-button>
          <el-button class="submit-button" type="primary" size="large" native-type="submit" :loading="loading">
            登录
          </el-button>
        </div>
      </el-form>
    </section>

    <div class="version">版本号：V1.0</div>

    <footer class="login-footer">
      <nav class="related-links" aria-label="相关链接">
        <strong>相关链接:</strong>
        <a
          v-for="link in relatedLinks"
          :key="link.name"
          :href="link.url"
          target="_blank"
          rel="noopener noreferrer"
        >
          {{ link.name }}
        </a>
      </nav>

      <div class="copyright">
        <p>版权所有 © 2026 陕西省水利电力勘测设计研究院（集团）有限公司-测绘分院</p>
        <p>
          备案号：陕ICP备20260517**号
          <span>公安备案图标 陕公网安备 6101900200***号</span>
          <span>技术支持：数字地理信息小组</span>
        </p>
        <p>地址：陕西省西安市碑林区大湘子庙街8号</p>
      </div>
    </footer>
  </main>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Lock, User } from '@element-plus/icons-vue'
import { authApi } from '../api/insar'
import { setSession } from '../stores/auth'

const router = useRouter()
const formRef = ref()
const loading = ref(false)

const form = reactive({
  username: '',
  password: ''
})

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const relatedLinks = [
  {
    name: '陕西省水利厅',
    url: 'https://slt.shaanxi.gov.cn/'
  },
  {
    name: '陕西水务发展集团有限公司',
    url: 'https://www.sxswfzjt.com/'
  },
  {
    name: '陕西省水利电力勘测设计研究院（集团）有限公司',
    url: 'https://www.sxswfzjt.com/news/info/364'
  }
]

function getLoginErrorMessage(error) {
  return error?.response?.data?.message || error?.message || '登录失败'
}

async function submit() {
  if (loading.value) {
    return
  }

  const valid = await formRef.value?.validate().catch(() => false)

  if (!valid) {
    return
  }

  loading.value = true

  try {
    const result = await authApi.login(form)
    setSession(result.token, result.user)
    router.replace('/dashboard')
  } catch (error) {
    ElMessage.error(getLoginErrorMessage(error))
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  position: relative;
  display: grid;
  place-items: center;
  min-height: 100vh;
  padding: 86px 24px 150px;
  box-sizing: border-box;
  overflow: hidden;
  background:
    linear-gradient(rgba(255, 255, 255, 0.08), rgba(0, 128, 166, 0.18)),
    url("../assets/login-bg.jpg") center/cover no-repeat;
  color: #2f343b;
}

.login-box {
  width: min(100%, 450px);
  min-height: 310px;
  padding: 38px 36px 34px;
  box-sizing: border-box;
  background: rgba(232, 239, 239, 0.86);
  border: 1px solid rgba(255, 255, 255, 0.76);
  border-radius: 8px;
  box-shadow: 0 18px 45px rgba(20, 66, 78, 0.28);
  backdrop-filter: blur(6px);
}

.login-title {
  margin: 0 0 24px;
  text-align: center;
  font-size: 28px;
  font-weight: 700;
  line-height: 1.25;
  color: #2d2f33;
}

.login-form {
  width: 100%;
}

.login-form :deep(.el-form-item) {
  margin-bottom: 20px;
}

.login-form :deep(.el-input__wrapper) {
  min-height: 40px;
  border-radius: 3px;
  box-shadow: none;
}

.login-form :deep(.el-input__inner) {
  color: #30343a;
}

.login-actions {
  display: flex;
  justify-content: flex-end;
  gap: 14px;
  margin-top: 2px;
}

.login-actions .el-button {
  width: 88px;
  height: 38px;
  margin: 0;
  border: 0;
  border-radius: 3px;
  font-weight: 700;
}

.more-button {
  color: #fff;
  background: #f5a623;
}

.more-button:hover,
.more-button:focus {
  color: #fff;
  background: #e79512;
}

.submit-button {
  background: #409eff;
}

.version {
  position: absolute;
  top: 16px;
  left: 12px;
  color: rgba(32, 37, 43, 0.88);
  font-size: 18px;
  font-weight: 700;
  text-shadow: 0 1px 3px rgba(255, 255, 255, 0.65);
}

.login-footer {
  position: absolute;
  right: 12px;
  bottom: 26px;
  left: 12px;
  min-height: 118px;
  color: #fff;
  font-size: 16px;
  font-weight: 700;
  line-height: 1.55;
  text-shadow: 0 2px 8px rgba(0, 55, 78, 0.45);
}

/* 左下角相关链接 */
.related-links {
  position: absolute;
  left: 0;
  bottom: 0;
  display: grid;
  gap: 2px;
  text-align: left;
}

.related-links a {
  color: inherit;
  text-decoration: none;
}

.related-links a:hover {
  text-decoration: underline;
}

/* 底部版权信息整体居中 */
.copyright {
  position: absolute;
  left: 50%;
  bottom: 0;
  transform: translateX(-50%);
  display: grid;
  justify-items: center;
  gap: 4px;
  width: max-content;
  max-width: 92vw;
  text-align: center;
  white-space: nowrap;
}

.copyright p {
  margin: 0;
}

.copyright span {
  margin-left: 20px;
}

@media (max-width: 900px) {
  .login-page {
    padding: 72px 18px 270px;
  }

  .login-footer {
    display: grid;
    gap: 14px;
    min-height: auto;
    font-size: 14px;
  }

  .related-links,
  .copyright {
    position: static;
  }

  .copyright {
    transform: none;
    justify-items: center;
    width: 100%;
    max-width: 100%;
    text-align: center;
    white-space: normal;
  }

  .copyright span {
    display: block;
    margin-left: 0;
  }
}

@media (max-width: 520px) {
  .login-box {
    padding: 30px 22px;
  }

  .login-title {
    font-size: 23px;
  }

  .login-actions {
    justify-content: stretch;
  }

  .login-actions .el-button {
    flex: 1;
  }
}
</style>