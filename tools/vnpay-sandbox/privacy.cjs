'use strict';
function redact(text, values) {
  let result=String(text);
  for(const value of values.filter(Boolean).sort((a,b)=>b.length-a.length)) result=result.split(value).join('[REDACTED]');
  return result.replace(/vnp_SecureHash=[0-9a-f]+/gi,'vnp_SecureHash=[REDACTED]');
}
module.exports={redact};