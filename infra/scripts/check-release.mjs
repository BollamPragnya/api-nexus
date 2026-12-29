import {readFileSync,statSync} from 'node:fs'
import {createHash} from 'node:crypto'

// Never print credentials, request bodies or raw errors to a CI log.
try {
  const target = new URL(process.env.NEXUS_CHECK_URL)
  const token = process.env.NEXUS_CI_TOKEN
  if (!token || target.username || target.password ||
      !(target.protocol === 'https:' || (target.protocol === 'http:' &&
      ['127.0.0.1','localhost','[::1]'].includes(target.hostname)))) throw Error()
  const file = process.argv[2]
  if (!/\.(json|ya?ml)$/i.test(file) || statSync(file).size > 1048576) throw Error()
  const bytes = readFileSync(file)
  const source = new TextDecoder('utf-8',{fatal:true,ignoreBOM:true}).decode(bytes)
  const format = /\.json$/i.test(file) ? 'JSON' : 'YAML'
  const response = await fetch(target,{method:'POST',redirect:'error',
    signal:AbortSignal.timeout(20000),
    headers:{'Content-Type':'application/json','X-Nexus-Token':token},
    body:JSON.stringify({source,format})})
  if (!response.ok) throw Error()
  const report = await response.json()
  if (report.checksum !== createHash('sha256').update(bytes).digest('hex') ||
      !['PASS','FAIL','REVIEW_REQUIRED'].includes(report.decision) ||
      !report.id || (report.decision === 'PASS' && (!report.baseline || !report.impact))) throw Error()
  console.log(report.decision)
  if (report.decision !== 'PASS') process.exitCode = 2
} catch {
  console.error('Release check could not be verified')
  process.exitCode = 1
}
