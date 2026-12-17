var out=document.getElementById("out"),as=document.getElementById("as");
function add(l){var d=document.createElement("div");d.textContent=l;if(l.indexOf("[ERROR]")>-1)d.className="e";else if(l.indexOf("[GAME]")>-1)d.className="g";else if(l.indexOf("[DEBUG]")>-1)d.className="d";out.appendChild(d);if(as.checked)window.scrollTo(0,document.body.scrollHeight)}
noctur.on("line",add);noctur.history().then(function(h){h.forEach(add)});
document.getElementById("cl").onclick=function(){out.textContent=""};
document.getElementById("cp").onclick=function(){navigator.clipboard.writeText(out.innerText)};