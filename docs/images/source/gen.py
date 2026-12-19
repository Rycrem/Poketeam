# Génère les maquettes HTML des écrans (données d'exemple, couleurs et textes repris de l'app).
import os
OUT=os.path.join(os.path.dirname(os.path.abspath(__file__)),'build')
os.makedirs(OUT,exist_ok=True)
NAMES=["NORMAL","FIGHTING","FLYING","POISON","GROUND","ROCK","BUG","GHOST","STEEL","FAIRY","FIRE","WATER","GRASS","ELECTRIC","PSYCHIC","ICE","DRAGON","DARK"]
R={"NORMAL":([],["ROCK","STEEL"],["GHOST"]),"FIGHTING":(["NORMAL","ROCK","STEEL","ICE","DARK"],["FLYING","POISON","BUG","PSYCHIC","FAIRY"],["GHOST"]),"FLYING":(["FIGHTING","BUG","GRASS"],["ROCK","STEEL","ELECTRIC"],[]),"POISON":(["GRASS","FAIRY"],["POISON","GROUND","ROCK","GHOST"],["STEEL"]),"GROUND":(["POISON","ROCK","STEEL","FIRE","ELECTRIC"],["BUG","GRASS"],["FLYING"]),"ROCK":(["FLYING","BUG","FIRE","ICE"],["FIGHTING","GROUND","STEEL"],[]),"BUG":(["GRASS","PSYCHIC","DARK"],["FIGHTING","FLYING","POISON","GHOST","STEEL","FIRE","FAIRY"],[]),"GHOST":(["GHOST","PSYCHIC"],["DARK"],["NORMAL"]),"STEEL":(["ROCK","ICE","FAIRY"],["STEEL","FIRE","WATER","ELECTRIC"],[]),"FIRE":(["BUG","STEEL","GRASS","ICE"],["ROCK","FIRE","WATER","DRAGON"],[]),"WATER":(["GROUND","ROCK","FIRE"],["WATER","GRASS","DRAGON"],[]),"GRASS":(["GROUND","ROCK","WATER"],["FLYING","POISON","BUG","STEEL","FIRE","GRASS","DRAGON"],[]),"ELECTRIC":(["FLYING","WATER"],["GRASS","ELECTRIC","DRAGON"],["GROUND"]),"PSYCHIC":(["FIGHTING","POISON"],["STEEL","PSYCHIC"],["DARK"]),"ICE":(["FLYING","GROUND","GRASS","DRAGON"],["STEEL","FIRE","WATER","ICE"],[]),"DRAGON":(["DRAGON"],["STEEL"],["FAIRY"]),"DARK":(["GHOST","PSYCHIC"],["FIGHTING","DARK","FAIRY"],[]),"FAIRY":(["FIGHTING","DRAGON","DARK"],["POISON","STEEL","FIRE"],[])}
def f(a,d):
    s,w,i=R[a]
    return 2 if d in s else .5 if d in w else 0 if d in i else 1
def against(a,ts):
    m=1
    for t in ts: m*=f(a,t)
    return m
COL={"NORMAL":"#9FA19F","FIGHTING":"#FF8000","FLYING":"#81B9EF","POISON":"#9141CB","GROUND":"#915121","ROCK":"#AFA981","BUG":"#91A119","GHOST":"#704170","STEEL":"#60A1B8","FAIRY":"#EF70EF","FIRE":"#E62829","WATER":"#2980EF","GRASS":"#3FA129","ELECTRIC":"#FAC000","PSYCHIC":"#EF4179","ICE":"#3DCEF3","DRAGON":"#5060E1","DARK":"#624D4E"}
def disp(t): return t.capitalize()
def chip(t): return f'<span class="chip" style="background:{COL[t]}">{disp(t)}</span>'
def icon(name,t): return f'<div class="ico" style="background:{COL[t]}">{name[0]}</div>'
def card(name,types,sub,trail=""):
    return f'<div class="card">{icon(name,types[0])}<div class="cc"><div class="ct">{name}</div><div class="tr">{"".join(chip(t) for t in types)}</div><div class="cs">{sub}</div></div>{trail}</div>'
def fmt(m):
    return {0:"0",0.25:"0,25",0.5:"0,5",1:"1",2:"2",4:"4"}[m]
TEAM=[("Infernape",["FIRE","FIGHTING"],"Niv. 34 · Jolly · Blaze","Flame Wheel / Mach Punch / U-turn / Nasty Plot"),
("Staraptor",["NORMAL","FLYING"],"Niv. 34 · Adamant · Intimidate","Brave Bird / Close Combat / Quick Attack / U-turn"),
("Luxray",["ELECTRIC"],"Niv. 33 · Adamant · Intimidate ★","Spark / Crunch / Ice Fang / Fire Fang"),
("Gastrodon",["WATER","GROUND"],"Niv. 32 · Bold · Storm Drain","Scald / Mud Bomb / Recover / Ancient Power"),
("Roserade",["GRASS","POISON"],"Niv. 33 · Timid · Natural Cure","Giga Drain / Sleep Powder / Toxic Spikes / Leech Seed"),
("Gabite",["DRAGON","GROUND"],"Niv. 32 · Jolly · Rough Skin","Dragon Claw / Dig / Rock Slide / Swords Dance")]
TABS=[("Équipe","face"),("Types","star"),("Pokédex","list"),("Zones","place"),("Conseils","info")]
SVG={"face":'<circle cx="12" cy="12" r="9" fill="none" stroke="currentColor" stroke-width="2"/><circle cx="9" cy="10" r="1.3" fill="currentColor"/><circle cx="15" cy="10" r="1.3" fill="currentColor"/><path d="M8 14.5c1.2 1.6 2.4 2.2 4 2.2s2.8-.6 4-2.2" stroke="currentColor" stroke-width="1.6" fill="none"/>',
"star":'<path d="M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1L3.2 9.5l6.1-.9z" fill="currentColor"/>',
"list":'<path d="M4 6h16M4 12h16M4 18h11" stroke="currentColor" stroke-width="2.2"/>',
"place":'<path d="M12 2a7 7 0 0 0-7 7c0 5 7 13 7 13s7-8 7-13a7 7 0 0 0-7-7zm0 9.5A2.5 2.5 0 1 1 12 6.5a2.5 2.5 0 0 1 0 5z" fill="currentColor"/>',
"info":'<circle cx="12" cy="12" r="10" fill="currentColor"/><path d="M12 10.5v6M12 7v.5" stroke="#fff" stroke-width="2.2" stroke-linecap="round"/>',
"gear":'<path d="M12 8.5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7zm8.6 4.6l1.9 1.5-1.9 3.3-2.3-.9a7.6 7.6 0 0 1-1.9 1.1l-.4 2.4h-3.8l-.4-2.4a7.6 7.6 0 0 1-1.9-1.1l-2.3.9-1.9-3.3 1.9-1.5a7.5 7.5 0 0 1 0-2.2L1.5 9.4l1.9-3.3 2.3.9a7.6 7.6 0 0 1 1.9-1.1L8 3.5h3.8l.4 2.4a7.6 7.6 0 0 1 1.9 1.1l2.3-.9 1.9 3.3-1.9 1.5a7.5 7.5 0 0 1 0 2.2z" fill="currentColor"/>',
"back":'<path d="M20 11H7.8l5.6-5.6L12 4l-8 8 8 8 1.4-1.4L7.8 13H20z" fill="currentColor"/>'}
def svg(k): return f'<svg viewBox="0 0 24 24" width="22" height="22">{SVG[k]}</svg>'
CSS=open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'style.css')).read()
def phone(title,body,tab=None,back=False):
    nav=""
    if tab is not None:
        nav='<div class="nav">'+"".join(f'<div class="ni{" sel" if l==tab else ""}"><div class="pill">{svg(i)}</div><div>{l}</div></div>' for l,i in TABS)+'</div>'
    top=f'<div class="top">{svg("back") if back else ""}<div class="tt">{title}</div>{"" if back else svg("gear")}</div>'
    return f'<div class="phone"><div class="status"><span>9:41</span><span>▾ ▮</span></div>{top}<div class="body">{body}</div>{nav}</div>'
def page(inner,w): return f'<!DOCTYPE html><html><head><meta charset="utf-8"><style>{CSS}</style></head><body style="width:{w}px">{inner}</body></html>'
def mcol(m):
    return "#424242" if m==0 else "#2E7D32" if m<1 else "#B71C1C" if m>2 else "#E53935" if m>1 else "transparent"
# Equipe
b='<div class="row"><span class="fchip sel">✓ Depuis la save</span><span class="fchip">Saisie manuelle</span></div>'
b+='<div class="small">LUCAS · 3 badge(s) · 14 h 32 min</div>'
for n,t,s,mv in TEAM: b+=card(n,t,s+"<br>"+mv)
b+='<div class="sec">Forces et faiblesses (défense)</div><table class="def"><tr><th></th>'+"".join(f'<th>{n[:6]}</th>' for n,*_ in TEAM)+'<th>Faibles</th><th>Résist.</th><th>Immun.</th></tr>'
for a in NAMES:
    ms=[against(a,t) for _,t,_,_ in TEAM]
    weak=sum(m>1 for m in ms); res=sum(0<m<1 for m in ms); imm=sum(m==0 for m in ms)
    b+=f'<tr><td>{chip(a)}</td>'+"".join(f'<td><div class="mc" style="background:{mcol(m)}">{"" if m==1 else "×"+fmt(m)}</div></td>' for m in ms)
    b+=f'<td class="{"bad" if weak>=2 else ""}">{weak}</td><td>{res}</td><td>{imm}</td></tr>'
b+='</table>'
equipe=phone("Équipe",b,"Équipe")
# Types
t='<div class="small">Lignes : type de l\'attaque · Colonnes : type du Pokémon qui défend</div><table class="tc"><tr><td></td>'+"".join(f'<td class="h" style="background:{COL[d]}">{disp(d)[:3]}</td>' for d in NAMES)+'</tr>'
for a in NAMES:
    t+=f'<tr><td class="rh" style="background:{COL[a]}">{disp(a)}</td>'
    for d in NAMES:
        v=f(a,d); bg,l={0:("#424242","0"),.5:("#E57373","½"),2:("#66BB6A","2")}.get(v,("transparent",""))
        t+=f'<td class="c" style="background:{bg}">{l}</td>'
    t+='</tr>'
t+='</table>'
types=phone("Types",t,"Types")
# Conseils
c='<div class="sec">Faiblesses partagées</div>'
for a in NAMES:
    ms=[against(a,tt) for _,tt,_,_ in TEAM]; w=sum(m>1 for m in ms)
    if w>=2: c+=f'<div class="lr">{chip(a)}<span>&nbsp; {w} membres faibles, {sum(m<1 for m in ms)} résistant(s)</span></div>'
c+='<div class="sec">Types d\'attaque manquants</div><div class="tr">'+chip("FAIRY")+"</div>"
c+='<div class="sec">Pokémon capturables qui comblent ces trous</div><span class="fchip sel">✓ Pas encore capturés seulement</span>'
c+=card("Magnemite",["ELECTRIC","STEEL"],"Couvre Fairy · Résiste à Ice, Flying<br>Où : Route 222, Fuego Ironworks")
c+=card("Bronzor",["STEEL","PSYCHIC"],"Couvre Fairy · Résiste à Ice, Dragon<br>Où : Mt. Coronet, Wayward Cave")
c+='<div class="sec">Vos Pokémon</div><div class="card col"><b>Gabite</b><div class="cs">IV : 31 / 24 / 18 / 9 / 22 / 30 · Jolly (+Vit, -Att. Spé.)</div><div class="cs err">⚠ Faiblesse ×4 à Ice</div></div>'
c+='<div class="sec">Prochain champion d\'arène</div><div class="row"><span>Badges :</span>'+"".join(f'<span class="fchip sm{" sel" if i==3 else ""}">{i}</span>' for i in range(8))+'</div>'
conseils=phone("Conseils",c,"Conseils")
# Historique
h='<div class="small">Une copie est faite dès l\'ajout de la save, à chaque changement détecté et avant chaque écriture.</div>'
for n,d,r,ok in [("backup_renegade_12.sav","19/12/2026 13:05","avant écriture",1),("backup_renegade_11.sav","18/12/2026 22:47","changement détecté",1),("backup_renegade_10.sav","18/12/2026 21:10","changement détecté",0),("backup_renegade_9.sav","17/12/2026 19:32","changement détecté",1),("backup_renegade_1.sav","02/12/2026 18:03","ajout de la save",1)]:
    h+=f'<div class="card col"><b>{"✓" if ok else "⚠"} {n}</b><div class="cs">{d} · {r} · 512 Ko</div>'+("" if ok else '<div class="cs err">Checksums invalides dans cette copie</div>')+'<div class="btns"><span>Restaurer</span><span>Exporter</span><span>Supprimer</span></div></div>'
hist=phone("Historique des saves",h,None,True)
for name,ph in [("equipe",equipe),("types",types),("conseils",conseils),("historique",hist)]:
    open(os.path.join(OUT,f'{name}.html'),'w').write(page(f'<div class="solo">{ph}</div>',420))
open(os.path.join(OUT,'apercu.html'),'w').write(page('<div class="hero"><div class="brand"><svg viewBox="30 30 48 48" width="64" height="64"><circle cx="54" cy="54" r="24" fill="#fff"/><path d="M30,54a24,24 0,0 1,48 0z" fill="#D32F2F"/><rect x="30" y="52" width="48" height="4" fill="#212121"/><circle cx="54" cy="54" r="8" fill="#212121"/><circle cx="54" cy="54" r="4" fill="#fff"/></svg><div><div class="bt">Poketeam</div><div class="bs">Analyse et édition de vos jeux Pokémon DS, à partir de votre ROM et de votre save, en local.</div></div></div><div class="phones">'+equipe+types+conseils+hist+'</div><div class="note">Maquettes avec des données d\'exemple</div></div>',1640))
