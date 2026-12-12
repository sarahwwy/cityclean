// Cross-platform request wrapper (H5 uses Vite proxy ''; mp-weixin uses configured API host)
// #ifdef H5
const BASE_URL = ''
// #endif
// #ifndef H5
const BASE_URL = 'http://localhost:8080'
// #endif

export function getToken(): string {
  return uni.getStorageSync('mp_token') || ''
}

export function setAuth(payload: any) {
  if (payload?.token) {
    uni.setStorageSync('mp_token', payload.token)
  }
  uni.setStorageSync('mp_user', payload?.user || null)
  uni.setStorageSync('mp_tenant', payload?.tenant || null)
}

export function clearAuth() {
  uni.removeStorageSync('mp_token')
  uni.removeStorageSync('mp_user')
  uni.removeStorageSync('mp_tenant')
}

export function request<T = any>(options: {
  url: string
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE'
  data?: any
}): Promise<T> {
  return new Promise((resolve, reject) => {
    const token = getToken()
    uni.request({
      url: BASE_URL + options.url,
      method: options.method || 'GET',
      data: options.data,
      header: {
        'Content-Type': 'application/json',
        ...(token ? { Authorization: `Bearer ${token}` } : {})
      },
      success: (res: any) => {
        const body = res.data
        if (res.statusCode === 401) {
          clearAuth()
          uni.reLaunch({ url: '/pages/login/login' })
          reject(new Error('未登录或令牌过期'))
          return
        }
        if (body && typeof body.code === 'number' && body.code !== 200) {
          uni.showToast({ title: body.message || '操作失败', icon: 'none', duration: 2600 })
          reject(new Error(body.message || '操作失败'))
          return
        }
        resolve(body?.data !== undefined ? body.data : body)
      },
      fail: (err) => {
        uni.showToast({ title: '网络连接失败', icon: 'none' })
        reject(err)
      }
    })
  })
}

export function uploadFile(filePath: string, moduleName = 'task'): Promise<any> {
  return new Promise((resolve, reject) => {
    const token = getToken()
    uni.uploadFile({
      url: BASE_URL + '/api/v1/mp/files/upload?module=' + moduleName,
      filePath,
      name: 'file',
      header: token ? { Authorization: `Bearer ${token}` } : {},
      success: (res) => {
        try {
          const body = JSON.parse(res.data)
          if (body.code === 200) {
            resolve(body.data)
          } else {
            uni.showToast({ title: body.message || '上传失败', icon: 'none' })
            reject(new Error(body.message))
          }
        } catch (e) {
          reject(e)
        }
      },
      fail: reject
    })
  })
}
