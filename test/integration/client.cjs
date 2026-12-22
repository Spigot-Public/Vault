const mc=require('minecraft-protocol')
const c=mc.createClient({host:'127.0.0.1',port:+process.argv[2],username:"VaultTester",version:'1.8.8',auth:'offline'})
let at=false
c.on('chat',d=>console.log('CHAT',d.message))
c.on('error',console.error);c.on('kick_disconnect',d=>console.log('KICK',d.reason))
c.on('end',()=>process.exit(0))
c.on('position',pos=>{if(!at)console.log("CONNECTED");at=true;c.write('position_look',{...pos,onGround:true})})
require('readline').createInterface({input:process.stdin}).on('line',s=>{
 if(s==='done')c.end()
 else c.write('chat',{message:s})
})
