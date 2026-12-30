#!/usr/bin/env python3
"""Convierte los datos de FoxAstur/atalaya-datos en radares.bin para HMI+.
Uso: python3 convertir.py radares.json [europa.json] radares.bin
Radares fijos, de tramo y camaras de semaforo. Datos derivados de OpenStreetMap: ODbL 1.0.
Espana y Portugal llevan el trazado de llegada. El resto de Europa solo el punto (marca 8).
No se incluyen Alemania, Suiza ni Francia: alli no se permite avisar del punto exacto."""
import json, math, struct, sys

TIPOS = ('RADAR_FIJO', 'RADAR_TRAMO', 'SEMAFORO')
FUERA = {'DE', 'CH', 'LI', 'FR'}

def pares(plano):
    return [(plano[i], plano[i + 1]) for i in range(0, len(plano) - 1, 2)]

def linea(puntos):
    puntos = puntos[-65535:]
    return struct.pack('>H', len(puntos)) + b''.join(struct.pack('>ii', round(la * 1e5), round(lo * 1e5)) for la, lo in puntos)

def cabecera(marcas, limite, rumbo, la, lo, via):
    via = via.encode('utf-8')[:40].decode('utf-8', 'ignore').encode('utf-8')
    return struct.pack('>BBhii', marcas, limite, -1 if rumbo is None else round(rumbo) % 360, round(la * 1e5), round(lo * 1e5)) \
        + struct.pack('>B', len(via)) + via

def iberia(datos):
    regs = []
    for p in datos['puntos']:
        if p['t'] not in TIPOS:
            continue
        tramo, semaforo = p['t'] == 'RADAR_TRAMO', p['t'] == 'SEMAFORO'
        aps = [a for a in map(pares, p.get('ap') or []) if len(a) > 1]
        rt = pares(p.get('rt') or [])
        if tramo and len(rt) < 2:
            if p.get('la2') is None:
                continue
            rt = []          # sin recorrido real no se puede medir la media
        if semaforo and not aps:
            continue
        marcas = (1 if tramo else 0) | (2 if p.get('vo') == 1 and not semaforo else 0) | (4 if semaforo else 0)
        r = cabecera(marcas, 0 if semaforo else min(int(p.get('v') or 0), 255), p.get('rb'), p['la'], p['lo'], str(p.get('c') or ''))
        r += struct.pack('>B', min(len(aps), 255)) + b''.join(linea(a) for a in aps[:255]) + linea(rt)
        regs.append(r)
    return regs

def europa(datos):
    regs, vistos, paises = [], {}, {}
    # Primero los que tienen limite: al quitar repetidos (varios nodos de una misma camara) queda el mas completo.
    for p in sorted(datos['puntos'], key=lambda p: (not p.get('v'), p['id'])):
        pais = p['id'].split(':')[1]
        if p['t'] not in TIPOS or pais in FUERA:
            continue
        celda = (round(p['la'] * 1000), round(p['lo'] * 1000))
        cerca = [q for a in (-1, 0, 1) for b in (-1, 0, 1) for q in vistos.get((celda[0] + a, celda[1] + b), [])]
        if any(q[2] == p['t'] and math.hypot(q[0] - p['la'], (q[1] - p['lo']) * math.cos(math.radians(p['la']))) * 111195 < 40 for q in cerca):
            continue
        vistos.setdefault(celda, []).append((p['la'], p['lo'], p['t']))
        tramo, semaforo, millas = p['t'] == 'RADAR_TRAMO', p['t'] == 'SEMAFORO', pais == 'GB'
        # Los pocos limites britanicos mezclan millas y km/h: no se usan.
        limite = 0 if semaforo or millas else int(p.get('v') or 0)
        if not 5 <= limite <= 150:
            limite = 0
        marcas = 8 | (1 if tramo else 0) | (4 if semaforo else 0) | (16 if millas else 0)
        regs.append(cabecera(marcas, limite, p.get('rb'), p['la'], p['lo'], str(p.get('c') or '')) + struct.pack('>BH', 0, 0))
        paises[pais] = paises.get(pais, 0) + 1
    return regs, paises

def main(origen, *resto):
    datos = json.load(open(origen, encoding='utf-8'))
    regs = iberia(datos)
    print(len(regs), 'en Espana y Portugal')
    if len(resto) > 1:
        otros, paises = europa(json.load(open(resto[0], encoding='utf-8')))
        regs += otros
        print(len(otros), 'en otros', len(paises), 'paises:', ' '.join(f'{k} {v}' for k, v in sorted(paises.items(), key=lambda x: -x[1])))
    ver = datos['version'][:10].encode()
    with open(resto[-1], 'wb') as f:
        f.write(b'RDR1' + struct.pack('>B', len(ver)) + ver + struct.pack('>I', len(regs)) + b''.join(regs))
    print(len(regs), 'en total, version', ver.decode())

if __name__ == '__main__':
    main(*sys.argv[1:])
