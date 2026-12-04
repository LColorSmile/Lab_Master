import test from 'node:test'
import assert from 'node:assert/strict'
import { validateBatchReservation as validate } from '../src/utils/batchReservation.js'

const now = new Date('2026-11-27T10:00:00').getTime()
const item = { equipmentId: 1, timeRange: ['2026-11-28 14:00', '2026-11-28 15:00'], purpose: '实验' }
const input = () => ({ title: '课程', items: [{ ...item }, { ...item, equipmentId: 2 }], equipment: [{ id: 1, name: '设备一', status: 'IDLE' }, { id: 2, name: '设备二', status: 'WORKING' }], rules: { minBatchItems: 2, maxBatchItems: 10, maxDurationHours: 8, maxDaysInAdvance: 7 }, now })
test('空闲和使用中的设备可预约未来时段', () => assert.equal(validate(input()), ''))
test('故障或不存在的设备提示具体条目', () => {
  const data = input(); data.equipment[1].status = 'FAULT'; assert.match(validate(data), /第 2 条.*设备二.*不可预约/)
  data.equipment.pop(); assert.match(validate(data), /第 2 条.*不可预约/)
})
test('今天零点和已过去的分钟不能提交', () => {
  for (const start of ['2026-11-27 00:00', '2026-11-27 09:59']) {
    const data = input(); data.items[0].timeRange = [start, '2026-11-28 00:00']; assert.match(validate(data), /开始时间不能早于/)
  }
})
test('缺失、非法、相同及倒置时段不能提交', () => {
  for (const range of [[], ['invalid', 'invalid'], ['2026-11-28 15:00', '2026-11-28 15:00'], ['2026-11-28 16:00', '2026-11-28 15:00']]) {
    const data = input(); data.items[0].timeRange = range; assert.notEqual(validate(data), '')
  }
})
test('空白用途不能绕过必填检查', () => { const data = input(); data.items[1].purpose = '  '; assert.match(validate(data), /第 2 条.*完整填写/) })
test('时长边界与提前预约限制', () => {
  const data = input(); data.items[0].timeRange = ['2026-11-28 08:00', '2026-11-28 16:00']; assert.equal(validate(data), '')
  data.items[0].timeRange[1] = '2026-11-28 16:01'; assert.match(validate(data), /不能超过 8 小时/)
  data.items[0].timeRange = ['2026-12-05 08:00', '2026-12-05 09:00']; assert.match(validate(data), /提前 7 天/)
})
test('批量开关与条数上限下限', () => {
  const data = input(); data.rules.enableBatch = 0; assert.match(validate(data), /已关闭/)
  data.rules.enableBatch = 1; data.rules.maxBatchItems = 1; assert.match(validate(data), /最多 1 条/)
  data.rules.maxBatchItems = 10; data.items.pop(); assert.match(validate(data), /至少 2 条/)
})
test('同批同设备不能重叠，但允许相邻不重叠时段', () => {
  const data = input(); data.items[1].equipmentId = 1; assert.match(validate(data), /第 2 条.*重叠/)
  data.items[1].timeRange = ['2026-11-28 15:00', '2026-11-28 16:00']; assert.equal(validate(data), '')
})
