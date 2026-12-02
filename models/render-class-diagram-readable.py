"""Render a partitioned UML reading view of class-diagram.mmd (requires Pillow).

Labels are selected verbatim from the canonical Mermaid source. The view shows
key members; the full model remains in class-diagram.mmd. Run from any directory.
"""
from pathlib import Path
import re
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent
SOURCE = (ROOT / 'class-diagram.mmd').read_text(encoding='utf-8')
MEMBERS = {name: [s.strip().lstrip('+') for s in body.splitlines()
                  if s.strip() and not s.strip().startswith('<<')]
           for name, body in re.findall(r'class (\S+) \{(.*?)\n    \}', SOURCE, re.S)}
W, H = 3600, 3260
im = Image.new('RGB', (W, H), '#eef2f7')
d = ImageDraw.Draw(im)
REG = 'C:/Windows/Fonts/msyh.ttc'
BOLD = 'C:/Windows/Fonts/msyhbd.ttc'
INK, MUTED, EDGE = '#172b45', '#536780', '#728399'

def font(size=30, bold=False):
    return ImageFont.truetype(BOLD if bold else REG, size)

def text(x, y, value, size=30, color=INK, bold=False, center=False):
    f = font(size, bold)
    if center:
        x -= d.textbbox((0, 0), value, font=f)[2] / 2
    d.text((x, y), value, font=f, fill=color)

def line(points, color=EDGE, width=3):
    d.line(points, fill=color, width=width, joint='curve')

def label(x, y, value, size=25):
    f=font(size)
    box=d.textbbox((0,0),value,font=f)
    width=box[2]
    d.rectangle((x-width/2-9,y-3,x+width/2+9,y+size+10),fill='white')
    text(x,y,value,size,MUTED,center=True)

def panel(x,y,w,h,title,subtitle,color):
    d.rounded_rectangle((x,y,x+w,y+h),radius=25,fill='white',outline='#dbe3ed',width=2)
    d.rounded_rectangle((x+30,y+32,x+40,y+91),radius=5,fill=color)
    text(x+62,y+27,title,40,bold=True)
    text(x+62,y+86,subtitle,24,MUTED)

def card(x,y,w,name,attrs=(),ops=(),color='#e7efff',ref=False):
    for member in (*attrs,*ops):
        assert member in MEMBERS[name], (name,member)
    header=68
    ah=28+len(attrs)*42 if attrs else 0
    oh=28+len(ops)*42 if ops else 0
    h=header+ah+oh
    d.rectangle((x,y,x+w,y+h),fill='white',outline=EDGE,width=2)
    d.rectangle((x+2,y+2,x+w-2,y+header-2),fill=color)
    text(x+w/2,y+14,name+('（引用）' if ref else ''),32,bold=True,center=True)
    if attrs or ops:
        line([(x,y+header),(x+w,y+header)],width=2)
    for i,item in enumerate(attrs):
        text(x+20,y+header+12+i*42,('' if name=='工单状态' else '+ ')+item,27)
    if attrs and ops:
        line([(x,y+header+ah),(x+w,y+header+ah)],width=2)
    for i,item in enumerate(ops):
        text(x+20,y+header+ah+12+i*42,'+ '+item,27)
    return (x,y,w,h)

def diamond(x,y):
    d.polygon([(x,y),(x+10,y+16),(x,y+32),(x-10,y+16)],fill=INK)

def row(x,y,left,right,relation,lc='1',rc='0..*',width=1490,composition=False):
    lw=360; rw=440
    d.rounded_rectangle((x,y,x+lw,y+57),radius=8,fill='#f0f4f9')
    d.rounded_rectangle((x+width-rw,y,x+width,y+57),radius=8,fill='#f0f4f9')
    text(x+lw/2,y+9,left,26,center=True)
    text(x+width-rw/2,y+9,right,26,center=True)
    a=x+lw; b=x+width-rw
    line([(a,y+29),(b,y+29)])
    if composition:
        d.polygon([(a,y+29),(a+16,y+19),(a+32,y+29),(a+16,y+39)],fill=INK)
    label(a+55,y+4,lc,22); label(b-45,y+4,rc,22)
    label((a+b)/2,y-4,relation,23)

text(100,45,'校园宿舍报修系统 · 分析类图',62,bold=True)
text(103,132,'分区阅读版  /  共用名称与 SRS、顺序图一致  /  展示关键属性与操作',29,MUTED)
PX=100; QX=1830; PW=1670
panel(PX,225,PW,1465,'01  工单与维修生命周期','先读：工单 → 维修轮次 → 本轮记录','#3c6fe0')
panel(QX,225,PW,1465,'02  账号、角色与报修地点','角色复用账号；地点和报修人明确归属','#209687')
panel(PX,1750,PW,1340,'03  附件、评价与通知','辅助对象独立排布；关系用短线逐条展示','#a06ac6')
panel(QX,1750,PW,1340,'04  系统职责与统一状态','系统协调业务对象；状态名称不另起别名','#d08a2d')

# 01: only the core composition tree, with no cross-region lines.
wo=card(145,400,630,'工单',
    ['唯一工单号','故障类别','故障描述','工单状态 当前状态','工单 主工单','工单 原工单'],
    ['核实并受理报修()','要求补充()','补充并重新提交()','确认修好()','提交未修好原因()'])
rr=card(1060,400,660,'维修轮次',
    ['轮次号','派发路径','本轮维修结果','进入待验收时间'],
    ['站内派单()','登记向总包转交()','接单()','登记维修进展()','提交本轮完工结果()'])
yy=650
line([(775,yy),(1060,yy)])
d.polygon([(775,yy),(793,yy-11),(811,yy),(793,yy+11)],fill=INK)
label(820,yy-40,'1'); label(1018,yy-40,'1..*')
label(916,yy+14,'保留历次处理',25)
bottom=rr[1]+rr[3]
diamond(1390,bottom)
line([(1390,bottom+32),(1390,1070)])
line([(395,1070),(1485,1070)])
for x, mult in [(395,'0..*'),(940,'0..1'),(1485,'0..*')]:
    line([(x,1070),(x,1170)])
    label(x+43,1112,mult,24)
label(1430,bottom+35,'1',24)
card(145,1170,500,'派单记录',['记录ID','派发路径','是否当前有效','变更原因'],['改派维修人员()','调整上门时段()'])
card(690,1170,500,'验收记录',['记录ID','验收结果','未修好原因','验收时间'])
card(1235,1170,500,'处理记录',['操作类型','前后状态','受阻原因','下一步'],['记录受阻原因()'])
text(150,1607,'◆ 组合：记录随所属工单 / 轮次保留；历史不因改派或返修覆盖。',25,MUTED)

# 02: inheritance followed by local location relationships and role references.
acc=card(2370,390,600,'业务账号',['账号ID','启用状态','邮箱'],['登录()','退出()'],color='#e1f3ee')
bottom=acc[1]+acc[3]
# Hollow triangle points towards the general account class.
d.polygon([(2670,bottom),(2657,bottom+24),(2683,bottom+24)],fill='white',outline=EDGE,width=3)
line([(2670,bottom+24),(2670,790)])
line([(2100,790),(3240,790)])
for x,name in [(2100,'学生'),(2670,'宿舍管理员'),(3240,'维修人员')]:
    line([(x,790),(x,835)])
    card(x-225,835,450,name,color='#e1f3ee')
row(1875,960,'宿舍管理员','楼栋','管理范围','0..*','0..*',width=1575)
card(1875,1070,570,'楼栋',['楼栋ID','名称'],color='#e1f3ee')
card(2860,1070,590,'报修地点',['地点ID','位置编号','地点类型','启用状态'],['新增地点()','编辑地点()','停用地点()'],color='#e1f3ee')
line([(2445,1155),(2860,1155)])
label(2480,1113,'1'); label(2805,1113,'0..*'); label(2650,1168,'包含')
row(1875,1518,'学生','工单','报修人','1','0..*',width=1575)
row(1875,1600,'报修地点','工单','故障位置','1','0..*',width=1575)

# 03: auxiliary classes and compact relationship rows.
card(145,1915,500,'附件',['附件ID','用途','格式','字节数','可见范围'],['上传照片()'],color='#f0e8fa')
card(690,1915,500,'评价',['评分','意见','提交时间'],['提交维修评价()'],color='#f0e8fa')
card(1235,1915,500,'通知任务',['事件标识','事件类型','发送状态','接收确认时间','失败原因'],['发送关键进度邮件()','重试发送()'],color='#f0e8fa')
for i,args in enumerate([
    ('工单','附件','照片归属','1','0..*',True),
    ('工单','评价','一次评价','1','0..1',True),
    ('维修轮次','通知任务','关键进度事件','1','0..*',True),
    ('维修轮次','附件','维修结果所属轮次','0..1','0..*',False),
    ('业务账号','处理记录 / 附件','操作人 / 上传人','1','0..*',False),
    ('学生','评价 / 通知任务','评价人 / 接收人','1','0..*',False),
]):
    a,b,c,l,r,comp=args
    row(150,2415+i*88,a,b,c,l,r,width=1570,composition=comp)
text(150,2967,'斜杠表示两条独立同多重性关联；不是把两个类合并。',25,MUTED)

# 04: system and state enumeration, then the remaining cross-region links.
card(1875,1915,870,'系统',[],MEMBERS['系统'],color='#fff0d9')
card(2875,1915,575,'工单状态',MEMBERS['工单状态'],color='#fff0d9')
text(1895,2325,'«control»  系统依赖：业务账号、工单、通知任务',25,MUTED)
text(1895,2380,'«enumeration»  工单.当前状态取值见右侧',25,MUTED)
for i,args in enumerate([
    ('宿舍管理员','工单','代录人','0..1','0..*'),
    ('宿舍管理员','派单记录','派单或代录经手人','1','0..*'),
    ('维修人员','派单记录','站内指派对象','0..1','0..*'),
    ('学生','验收记录','主工单报修人验收','1','0..*'),
]):
    row(1875,2470+i*88,*args,width=1575)
text(1895,2850,'返修：原单 → 待返修，保留前轮并新增维修轮次。',27,bold=True)
text(1895,2900,'复发：关闭后另建新单，原单保持已关闭。',27,bold=True)
text(1895,2950,'每轮最多一条当前有效派单记录、一条有效验收记录。',25,MUTED)
text(1895,2995,'稍后验收或超时标记均保持“待验收”。',25,MUTED)

text(103,3130,'图例：实线 = 关联   ◆ = 组合   空心三角 = 继承   1 / 0..1 / 0..* / 1..* = 多重性',28,MUTED)
text(103,3182,'阅读说明：为便于浏览，仅列关键成员；完整属性、操作和约束以 class-diagram.mmd 与命名交接表为准。',26,MUTED)
output=ROOT/'class-diagram-readable.png'
im.save(output,dpi=(220,220))
print(output)
