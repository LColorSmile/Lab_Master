import { use } from 'echarts/core'
import { LineChart, BarChart, PieChart, HeatmapChart } from 'echarts/charts'
import {
  GridComponent, TooltipComponent, LegendComponent, CalendarComponent,
  VisualMapContinuousComponent, MarkLineComponent
} from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

use([
  LineChart, BarChart, PieChart, HeatmapChart,
  GridComponent, TooltipComponent, LegendComponent, CalendarComponent,
  VisualMapContinuousComponent, MarkLineComponent, CanvasRenderer
])

export { init, graphic } from 'echarts/core'
