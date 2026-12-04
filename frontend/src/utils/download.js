/**
 * Blob 下载工具
 * 统一处理后端返回文件流的下载
 */

/**
 * 触发浏览器下载 Blob 文件
 * @param {Blob} blob - 后端返回的 Blob 对象
 * @param {string} filename - 建议的文件名（如果后端有 Content-Disposition 会优先用）
 */
export function downloadBlob(blob, filename) {
  if (!(blob instanceof Blob)) {
    console.warn('downloadBlob: 参数不是 Blob 对象', blob)
    return
  }

  // 构造下载链接
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename || `export_${Date.now()}.xlsx`

  // 触发点击
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)

  // 释放 URL
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

/**
 * 从 response headers 中提取文件名
 * @param {Object} headers - axios response.headers
 * @returns {string|null}
 */
export function extractFilename(headers) {
  const disposition = headers?.['content-disposition'] || headers?.['Content-Disposition']
  if (!disposition) return null

  // 支持 UTF-8 编码的文件名
  const utf8Match = disposition.match(/filename\*=UTF-8''([^;]+)/i)
  if (utf8Match) {
    return decodeURIComponent(utf8Match[1].trim())
  }

  const match = disposition.match(/filename="?([^"]+)"?/i)
  if (match) {
    return decodeURIComponent(match[1].trim())
  }

  return null
}
