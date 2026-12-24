// Local verification of the Figma importer's layout. No network or provider access.
import { readFileSync, writeFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import assert from 'node:assert/strict'
const file = name => new URL(name,import.meta.url)
const pages = runInNewContext(readFileSync(file('code.js'),'utf8').split('async function importObsidian')[0] + '\nscreens()')
assert.equal(pages.length,12)
const xml = ['<svg xmlns="http://www.w3.org/2000/svg" width="1776" height="2838" viewBox="0 0 1776 2838" role="img" aria-labelledby="summary">',
 '<title id="summary">Mila · Obsidian · dwanaście makiet Android</title>',
 '<rect width="1776" height="2838" fill="#25252A"/>',
 '<g font-family="Roboto, Arial, sans-serif">']
const escape = s => s.replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;')
for(const [i,page] of pages.entries()) {
  const x = 60 + (i % 4) * 422
  const y = 86 + Math.floor(i/4) * 925
  const stop = page.elements.find(e=>e.value === 'Zakończ rozmowę')
  if(i>=1&&i<=7)assert.equal(stop.y,752)
  xml.push(`<g id="view-${i+1}" transform="translate(${x} ${y})"><title>${escape(page.name)}</title>`,
    `<text fill="#E0E0E6" x="0" y="-20" font-size="19">${escape(page.name)}</text>`,
    '<rect width="390" height="836" rx="32" fill="#0D0D0F"/>')
  for(const e of page.elements) {
    assert.ok(e.x>=0&&e.y>=0&&e.x+e.w<=390&&e.y+e.h<=836,e.name)
    if(e.value) {
      const px = e.x + (e.align==='LEFT'?0:e.align==='RIGHT'?e.w:e.w/2)
      const anchor = e.align==='LEFT'?'start':e.align==='RIGHT'?'end':'middle'
      xml.push(`<text fill="${e.c}" font-size="${e.size}" x="${px}" y="${e.y+e.size}" text-anchor="${anchor}" font-weight="${e.medium?500:400}">${escape(e.value)}</text>`)
    } else xml.push(`<rect x="${e.x}" y="${e.y}" width="${e.w}" height="${e.h}" rx="${e.r}" fill="${e.c}"/>`)
  }
  xml.push('</g>')
}
xml.push('</g></svg>')
writeFileSync(file('Obsidian047.svg'),xml.join('\n')+'\n')
console.log('Ekrany',pages.length,'teksty',xml.filter(l=>l.startsWith('<text')).length)
