'use strict';
const test=require('node:test');
const assert=require('node:assert/strict');
const {redact}=require('./privacy.cjs');
test('redacts complete literal secret values without treating them as patterns',()=>{
 const value='fake-secret-with.+[]$characters';
 const result=redact('prefix '+value+' suffix '+value,[value]);
 assert.equal(result,'prefix [REDACTED] suffix [REDACTED]');
});
test('redacts overlapping credentials from longest to shortest',()=>{
 const result=redact('fake-key-ABCDEFGH and ABCDEFGH',['ABCDEFGH','fake-key-ABCDEFGH']);
 assert.equal(result,'[REDACTED] and [REDACTED]');
});
test('strips signed URL hashes and tolerates absent credentials',()=>{
 assert.equal(redact('vnp_SecureHash=abc01234&other=1',['',null]),'vnp_SecureHash=[REDACTED]&other=1');
});