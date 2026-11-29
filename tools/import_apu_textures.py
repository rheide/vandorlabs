#!/usr/bin/env python3
"""Split the two 3 x 2 APU sheets into 140px selectable panels without moving existing material IDs.

Each 512px tile is reduced on a 70px grid with area averaging, lightly sharpened and enlarged 2x with
nearest-neighbour, like the Storage sets. The bottom plate appears in both sheets; only the second sheet's
copy is kept. The APU block uses the second sheet, with a Fluid Port In face instead of its plain side panel.
"""
import argparse,json
from pathlib import Path
from PIL import Image,ImageFilter
ROOT=Path(__file__).resolve().parents[1]
# (sheet index, column, row, name, label, category)
TILES=[(0,0,0,'power_panel','APU Power Panel','Tech'),(0,1,0,'braced_panel','APU Braced Panel','Hull'),
       (0,2,0,'teal_hull','APU Teal Hull','Hull'),(0,0,1,'radiator','APU Radiator','Tech'),
       (0,1,1,'intake_vents','APU Intake Vents','Tech'),
       (1,0,0,'fan','APU Fan','Tech'),(1,1,0,'service_panel','APU Service Panel','Hull'),
       (1,2,0,'turbine','APU Turbine','Tech'),(1,0,1,'generator_panel','APU Generator Panel','Tech'),
       (1,1,1,'exhaust','APU Exhaust','Tech'),(1,2,1,'base_plate','APU Base Plate','Hull')]
def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('apu1',type=Path);p.add_argument('apu2',type=Path);a=p.parse_args()
    sheets=[Image.open(a.apu1).convert('RGB'),Image.open(a.apu2).convert('RGB')]
    for sheet in sheets:
        if sheet.size[0]*2!=sheet.size[1]*3:raise SystemExit(f'expected a 3 x 2 sheet, got {sheet.size}')
    target=ROOT/'texture-packs/additional/assets/vandorlabs/textures/blocks/apu';target.mkdir(parents=True,exist_ok=True)
    catalog=ROOT/'generated-resources/assets/vandorlabs/data/unified_textures.json';entries=json.loads(catalog.read_text());existing={e['id']:e for e in entries}
    for sheet,column,row,name,label,category in TILES:
        image=sheets[sheet];size=image.size[1]//2
        panel=image.crop((column*size,row*size,(column+1)*size,(row+1)*size))
        panel=panel.resize((70,70),Image.Resampling.BOX).filter(ImageFilter.UnsharpMask(radius=0.65,percent=85,threshold=3)).resize((140,140),Image.Resampling.NEAREST)
        panel.save(target/(name+'.png'),optimize=True)
        entry={'id':'apu_'+name,'label':label,'category':category,'source':'apu/'+name}
        if entry['id'] in existing:existing[entry['id']].update(entry)
        else:entries.append(entry)
    catalog.write_text(json.dumps(entries,indent=2)+'\n')
    print(f'Imported {len(TILES)} APU panels')
if __name__=='__main__':main()
