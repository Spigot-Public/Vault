const mc=require('minecraft-protocol')
const clients=[]
let ready=0
let stop=false
for(let i=0;i<32;i++)setTimeout(()=>{
 const c=mc.createClient({host:'127.0.0.1',port:+process.argv[2],username:i===0?"VaultTester":"VaultQ"+i,version:'1.8.8',auth:'offline'})
 clients.push(c)
 let at=false
 c.on('error',console.error)
 c.on('kick_disconnect',d=>console.log('KICK',d.reason))
 c.on('end',()=>{if(!stop){console.error('unexpected disconnect',i);process.exit(1)}})
 c.on('position',pos=>{
   if(!at && ++ready===32)console.log("CONNECTED")
   at=true
   c.write('position_look',{...pos,onGround:true})
 })
},i*90)
require('readline').createInterface({input:process.stdin}).on('line',s=>{
 if(s==='done'){stop=true;clients.forEach(c=>c.end());setTimeout(()=>process.exit(0),250)}
})
