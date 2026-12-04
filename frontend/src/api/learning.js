import request from '@/utils/request'
export const getLearningBans = () => request.get('/learning/my')
export const startLearning = id => request.post(`/learning/blacklists/${id}/start`)
export const readArticle = (task, article, data) => request.post(`/learning/tasks/${task}/articles/${article}`, data)
export const releaseBlacklist = task => request.post(`/learning/tasks/${task}/release`)
export const getCourse = () => request.get('/learning/course')
export const saveCourse = data => request.put('/learning/course', data)
export const getLearningHistory = () => request.get('/learning/history')
