// Run with Node after exporting the VectorCraft artboards as SVG.
import { readFileSync, writeFileSync, mkdirSync, readdirSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { resolve } from 'node:path'
const root = fileURLToPath(new URL('.', import.meta.url))
function vector(board, module, name, size, crop = false, dark = false) {
  const file = readdirSync(root + 'svg').find(f => f.startsWith(board + '-'))
  const svg = readFileSync(root + 'svg/' + file, 'utf8')
  if (/<(path|circle|ellipse|image|text|line)\b|transform=/.test(svg)) throw Error('Flatten artwork: ' + file)
  let [,w,h] = svg.match(/viewBox="0 0 (\d+) (\d+)"/).map(Number)
  const shapes = [...svg.matchAll(/<(polygon|rect)\b[^>]+>/g)].map(([tag,type]) => {
    const a = Object.fromEntries([...tag.matchAll(/([\w-]+)="([^"]+)"/g)].map(([,k,v])=>[k,v]))
    const points = type==='polygon' ? a.points.trim().split(/\s+/).map(p=>p.split(',').map(Number))
      : [[0,0],[w,0],[w,h],[0,h]]
    if (!/^#[a-f0-9]{6}$/i.test(a.fill) || (type==='rect' && (+a.width!==w || +a.height!==h))) throw Error(file)
    return {points,fill:dark && a.fill==='#f4f5fa' ? '#10151f' : a.fill}
  })
  if (!shapes.length) throw Error(file)
  const pts = shapes.flatMap(s=>s.points)
  const min = i=>Math.min(...pts.map(p=>p[i]))
  const max = i=>Math.max(...pts.map(p=>p[i]))
  const x=crop?min(0):0, y=crop?min(1):0
  if (crop) {w=max(0)-x; h=max(1)-y}
  const paths = shapes.map(({points,fill})=>{
    const d=points.map(([a,b])=>[+(a-x).toFixed(3),+(b-y).toFixed(3)].join(',')).join('L')
    return '    <path android:fillColor="'+fill+'" android:pathData="M'+d+'Z" />'
  })
  const dir=resolve(root,'../..',module,'src/main/res/drawable')
  mkdirSync(dir,{recursive:true})
  writeFileSync(resolve(dir,name+'.xml'),[
    '<?xml version="1.0" encoding="utf-8"?>',
    '<!-- Generated from '+file+' by design/m7a/android.mjs -->',
    '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
    '    android:width="'+size+'dp" android:height="'+ +(size*h/w).toFixed(3)+'dp"',
    '    android:viewportWidth="'+ +w.toFixed(3)+'" android:viewportHeight="'+ +h.toFixed(3)+'">',
    ...paths,'</vector>',''
  ].join('\n'))
}
for (const module of ['app','app-tv','app-remote']) {
  const ids=module==='app-remote'?['15','16','17']:['07','08','09']
  ;['foreground','background','monochrome'].forEach((part,i)=>vector(ids[i],module,'ic_launcher_'+part,108))
}
vector('11','app-tv','tv_banner',320)
for(const dark of [false,true]) {
  const suffix=dark?'_dark':''
  vector('13','feature/designsystem','m7a_header'+suffix,108,true,dark)
  vector('15','feature/designsystem','m7a_remote'+suffix,40,true,dark)
}
vector('10','feature/designsystem','m7a_intro',144,true)
