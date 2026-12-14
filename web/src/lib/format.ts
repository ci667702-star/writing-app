const number = new Intl.NumberFormat('ko-KR')

function pad(n: number): string {
  return n.toString().padStart(2, '0')
}

export const Formatters = {
  count: (value: number) => number.format(value),
  chars: (value: number) => `${number.format(value)}자`,
  date(millis: number): string {
    const d = new Date(millis)
    return `${d.getFullYear()}.${pad(d.getMonth() + 1)}.${pad(d.getDate())}`
  },
  time(millis: number): string {
    const d = new Date(millis)
    const h = d.getHours()
    return `${h < 12 ? '오전' : '오후'} ${h % 12 === 0 ? 12 : h % 12}:${pad(d.getMinutes())}`
  },
  dateTime(millis: number): string {
    const d = new Date(millis)
    return `${Formatters.date(millis)} ${pad(d.getHours())}:${pad(d.getMinutes())}`
  },
  fileStamp(millis: number): string {
    const d = new Date(millis)
    return `${d.getFullYear()}${pad(d.getMonth() + 1)}${pad(d.getDate())}_${pad(d.getHours())}${pad(d.getMinutes())}`
  },
  /** 오늘이면 시각, 올해면 "M월 d일", 그 외에는 전체 날짜 */
  relative(millis: number): string {
    const d = new Date(millis)
    const now = new Date()
    if (d.toDateString() === now.toDateString()) return Formatters.time(millis)
    if (d.getFullYear() === now.getFullYear()) return `${d.getMonth() + 1}월 ${d.getDate()}일`
    return Formatters.date(millis)
  },
  fileSize(bytes: number): string {
    if (bytes < 1024) return `${bytes} B`
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
  },
}
