insert into document(kind,title,detail,qty,amount,status,parent_id,owner) values
  ('order','客户','传动轴',100,26000,'已排产',null,'sales'),
  ('work','传动轴','订单 #1',100,0,'已完工',1,'factory'),
  ('batch','传动轴','订单 #1',100,0,'已检',2,'factory'),
  ('reject','传动轴','划痕',2,0,'已报废',3,'quality'),
  ('lot','传动轴','订单 #1',98,0,'已发完',3,'quality'),
  ('shipment','传动轴','订单 #1',98,0,'已发货',5,'warehouse')
