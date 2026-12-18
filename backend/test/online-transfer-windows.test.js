import test from 'node:test';
import assert from 'node:assert/strict';
import { transferWindowStatus } from '../src/online-transfer-windows.mjs';
const start='2027-01-10T02:00:00.000Z', mid='2027-01-29T02:00:00.000Z';
test('pre-season transfer window opens five days before round one',()=>{
 assert.equal(transferWindowStatus(start,mid,new Date('2027-01-06T02:00:00.000Z')).window,'pre_season');
 assert.equal(transferWindowStatus(start,mid,new Date('2027-01-10T02:00:00.000Z')).is_open,false);
});
test('mid-season transfer window spans three days around round 19',()=>{
 assert.equal(transferWindowStatus(start,mid,new Date('2027-01-28T02:00:00.000Z')).window,'mid_season');
 assert.equal(transferWindowStatus(start,mid,new Date('2027-01-31T02:00:00.000Z')).is_open,false);
});
test('closed window reports next opening and missing schedule fails closed',()=>{
 const x=transferWindowStatus(start,mid,new Date('2027-01-20T02:00:00.000Z'));
 assert.equal(x.is_open,false); assert.equal(x.next_window_at,'2027-01-28T02:00:00.000Z');
 assert.equal(transferWindowStatus(null,null).is_open,false);
});
