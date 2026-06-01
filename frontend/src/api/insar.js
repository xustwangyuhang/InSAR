import request from './request'

export const authApi = {
  login: (data) => request.post('/api/auth/login', data),
  info: () => request.get('/api/auth/info')
}

export const projectApi = {
  list: () => request.get('/api/projects'),
  create: (data) => request.post('/api/projects', data),
  update: (id, data) => request.put(`/api/projects/${id}`, data),
  uploadPhoto: (id, formData) => request.post(`/api/projects/${id}/photo`, formData),
  remove: (id) => request.delete(`/api/projects/${id}`)
}

export const dashboardApi = {
  overview: (projectId) => request.get('/api/dashboard/overview', { params: { projectId } }),
  riskCount: (projectId) => request.get('/api/dashboard/risk-count', { params: { projectId } }),
  topDeformation: (projectId) => request.get('/api/dashboard/top-deformation', { params: { projectId } }),
  warnings: (projectId) => request.get('/api/dashboard/warnings', { params: { projectId } }),
  trend: (projectId) => request.get('/api/dashboard/trend', { params: { projectId } })
}

export const pointApi = {
  list: (params) => request.get('/api/points', { params }),
  detail: (id) => request.get(`/api/points/${id}`),
  timeseries: (id) => request.get(`/api/points/${id}/timeseries`),
  update: (id, data) => request.put(`/api/points/${id}`, data),
  remove: (id) => request.delete(`/api/points/${id}`)
}

export const productApi = {
  list: (projectId) => request.get('/api/products', { params: { projectId } }),
  upload: (formData) => request.post('/api/products/upload-geotiff', formData),
  tiles: (id) => request.post(`/api/products/${id}/tiles`),
  remove: (id) => request.delete(`/api/products/${id}`)
}

export const demApi = {
  list: (projectId) => request.get('/api/dem', { params: { projectId } }),
  upload: (formData) => request.post('/api/dem/upload', formData),
  tiles: (id) => request.post(`/api/dem/${id}/tiles`),
  remove: (id) => request.delete(`/api/dem/${id}`)
}

export const profileAnalysisApi = {
  sample: (data) => request.post('/api/profile-analysis/sample', data),
  pointTimeSeries: (data) => request.post('/api/profile-analysis/point-timeseries', data, { timeout: 120000 }),
  pointTimeSeriesCsv: (formData) => request.post('/api/profile-analysis/point-timeseries-csv', formData, {
    timeout: 120000,
    responseType: 'blob'
  })
}

export const csvApi = {
  uploadPoints: (formData) => request.post('/api/csv/upload-points', formData),
  importRecords: (projectId) => request.get('/api/import-records', { params: { projectId } })
}

export const warningApi = {
  list: (params) => request.get('/api/warnings', { params }),
  handle: (id, data) => request.post(`/api/warnings/${id}/handle`, data)
}

export const userApi = {
  list: () => request.get('/api/users'),
  create: (data) => request.post('/api/users', data),
  update: (id, data) => request.put(`/api/users/${id}`, data),
  remove: (id) => request.delete(`/api/users/${id}`)
}
